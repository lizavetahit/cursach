package ua.kpi.shell.server.domain.query;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import ua.kpi.shell.common.Commands;
import ua.kpi.shell.common.ShellException;

/**
 * Розбирає запит пошуку та будує дерево виразів методом рекурсивного спуску.
 *
 * <pre>
 * query     = or
 * or        = and { "OR" and }
 * and       = not { "AND" not }
 * not       = "NOT" not | primary
 * primary   = "(" or ")" | condition | маска
 * condition = field operator value
 * field     = name | ext | size | modified | type
 * operator  = LIKE | = | != | &gt; | &gt;= | &lt; | &lt;=
 * </pre>
 */
public final class SearchQueryParser {

    private enum Kind { WORD, STRING, OP, LPAREN, RPAREN, END }

    private record Token(Kind kind, String text, int pos) {
    }

    private final String source;
    private List<Token> tokens;
    private int index;

    private SearchQueryParser(String source) {
        this.source = source;
    }

    public static Expression parse(String query) throws ShellException {
        if (query == null || query.isBlank()) {
            throw new ShellException(Commands.ERR_SYNTAX, "Порожній запит пошуку", 0);
        }
        SearchQueryParser p = new SearchQueryParser(query);
        p.tokens = p.tokenize();
        Expression e = p.parseOr();
        Token t = p.peek();
        if (t.kind() != Kind.END) {
            throw p.error("Несподіваний фрагмент «" + t.text() + "»", t.pos());
        }
        return e;
    }

    private ShellException error(String msg, int pos) {
        return new ShellException(Commands.ERR_SYNTAX, msg + " (позиція " + (pos + 1) + ")", pos);
    }

    private List<Token> tokenize() throws ShellException {
        List<Token> list = new ArrayList<>();
        int i = 0;
        int n = source.length();
        while (i < n) {
            char c = source.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
            } else if (c == '(') {
                list.add(new Token(Kind.LPAREN, "(", i++));
            } else if (c == ')') {
                list.add(new Token(Kind.RPAREN, ")", i++));
            } else if (c == '"') {
                int start = i++;
                StringBuilder sb = new StringBuilder();
                while (i < n && source.charAt(i) != '"') {
                    sb.append(source.charAt(i++));
                }
                if (i >= n) {
                    throw error("Не закрито лапки", start);
                }
                i++;
                list.add(new Token(Kind.STRING, sb.toString(), start));
            } else if (c == '=' || c == '!' || c == '<' || c == '>') {
                int start = i;
                StringBuilder sb = new StringBuilder().append(c);
                i++;
                if (i < n && source.charAt(i) == '=') {
                    sb.append('=');
                    i++;
                }
                if (Comparison.of(sb.toString()) == null) {
                    throw error("Невідомий оператор «" + sb + "»", start);
                }
                list.add(new Token(Kind.OP, sb.toString(), start));
            } else {
                int start = i;
                while (i < n && !Character.isWhitespace(source.charAt(i)) && "()\"=!<>".indexOf(source.charAt(i)) < 0) {
                    i++;
                }
                list.add(new Token(Kind.WORD, source.substring(start, i), start));
            }
        }
        list.add(new Token(Kind.END, "кінець запиту", n));
        return list;
    }

    private Token peek() {
        return tokens.get(index);
    }

    private Token next() {
        return tokens.get(index++);
    }

    private boolean isKeyword(Token t, String kw) {
        return t.kind() == Kind.WORD && t.text().equalsIgnoreCase(kw);
    }

    private Expression parseOr() throws ShellException {
        Expression left = parseAnd();
        while (isKeyword(peek(), "OR")) {
            next();
            left = new OrExpression(left, parseAnd());
        }
        return left;
    }

    private Expression parseAnd() throws ShellException {
        Expression left = parseNot();
        while (isKeyword(peek(), "AND")) {
            next();
            left = new AndExpression(left, parseNot());
        }
        return left;
    }

    private Expression parseNot() throws ShellException {
        if (isKeyword(peek(), "NOT")) {
            next();
            return new NotExpression(parseNot());
        }
        return parsePrimary();
    }

    private Expression parsePrimary() throws ShellException {
        Token t = peek();
        if (t.kind() == Kind.LPAREN) {
            next();
            Expression e = parseOr();
            Token close = next();
            if (close.kind() != Kind.RPAREN) {
                throw error("Очікувалась закриваюча дужка", close.pos());
            }
            return e;
        }
        if (t.kind() == Kind.STRING) {
            next();
            return new NameExpression(t.text(), false, false);
        }
        if (t.kind() != Kind.WORD || isKeyword(t, "AND") || isKeyword(t, "OR")) {
            throw error("Очікувалась умова, а знайдено «" + t.text() + "»", t.pos());
        }
        String lower = t.text().toLowerCase(Locale.ROOT);
        boolean isField = List.of("name", "ext", "size", "modified", "type").contains(lower);
        Token after = tokens.get(index + 1);
        boolean hasOperator = after.kind() == Kind.OP || isKeyword(after, "LIKE");
        if (!isField || !hasOperator) {
            next();
            return new NameExpression(t.text(), false, false);
        }
        next();
        Token opTok = next();
        Token valTok = next();
        if (valTok.kind() != Kind.WORD && valTok.kind() != Kind.STRING) {
            throw error("Після оператора очікувалось значення", valTok.pos());
        }
        return condition(lower, opTok, valTok);
    }

    private Expression condition(String field, Token opTok, Token valTok) throws ShellException {
        boolean like = isKeyword(opTok, "LIKE");
        String op = like ? "LIKE" : opTok.text();
        String value = valTok.text();
        switch (field) {
            case "name" -> {
                requireOp(op, opTok, "LIKE", "=", "!=");
                return new NameExpression(value, !like, "!=".equals(op));
            }
            case "ext" -> {
                requireOp(op, opTok, "LIKE", "=", "!=");
                return new ExtensionExpression(value, like, "!=".equals(op));
            }
            case "type" -> {
                requireOp(op, opTok, "=", "!=");
                String v = value.toLowerCase(Locale.ROOT);
                boolean dir;
                if (v.equals("dir") || v.equals("folder") || v.equals("directory")) {
                    dir = true;
                } else if (v.equals("file")) {
                    dir = false;
                } else {
                    throw error("Значення type має бути file або dir", valTok.pos());
                }
                return new TypeExpression(dir, "!=".equals(op));
            }
            case "size" -> {
                requireOp(op, opTok, "=", "!=", ">", ">=", "<", "<=");
                return new SizeExpression(Comparison.of(op), parseSize(value, valTok.pos()));
            }
            default -> {
                requireOp(op, opTok, "=", "!=", ">", ">=", "<", "<=");
                try {
                    return new ModifiedExpression(Comparison.of(op), LocalDate.parse(value));
                } catch (DateTimeParseException e) {
                    throw error("Дата має бути у форматі РРРР-ММ-ДД", valTok.pos());
                }
            }
        }
    }

    private void requireOp(String op, Token tok, String... allowed) throws ShellException {
        for (String a : allowed) {
            if (a.equals(op)) {
                return;
            }
        }
        throw error("Оператор «" + op + "» не підходить для цього поля", tok.pos());
    }

    private long parseSize(String s, int pos) throws ShellException {
        String t = s.trim().toUpperCase(Locale.ROOT);
        long mult = 1;
        if (t.endsWith("KB")) {
            mult = 1024L;
            t = t.substring(0, t.length() - 2);
        } else if (t.endsWith("MB")) {
            mult = 1024L * 1024;
            t = t.substring(0, t.length() - 2);
        } else if (t.endsWith("GB")) {
            mult = 1024L * 1024 * 1024;
            t = t.substring(0, t.length() - 2);
        } else if (t.endsWith("B")) {
            t = t.substring(0, t.length() - 1);
        }
        try {
            return Math.multiplyExact(Long.parseLong(t.trim()), mult);
        } catch (NumberFormatException | ArithmeticException e) {
            throw error("Некоректний розмір «" + s + "» (приклад: 10MB)", pos);
        }
    }
}
