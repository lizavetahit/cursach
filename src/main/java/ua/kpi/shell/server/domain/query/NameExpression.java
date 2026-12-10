package ua.kpi.shell.server.domain.query;

import java.util.regex.Pattern;
import ua.kpi.shell.server.domain.FileSystemNode;

/** name LIKE маска | name = ім'я | name != ім'я (без урахування регістру). */
public final class NameExpression implements Expression {
    private final Pattern pattern;
    private final boolean negate;

    public NameExpression(String mask, boolean exactOnly, boolean negate) {
        this.negate = negate;
        this.pattern = exactOnly ? Pattern.compile(Pattern.quote(mask), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE)
                : globToRegex(mask);
    }

    static Pattern globToRegex(String glob) {
        StringBuilder sb = new StringBuilder();
        StringBuilder lit = new StringBuilder();
        for (int i = 0; i < glob.length(); i++) {
            char c = glob.charAt(i);
            if (c == '*' || c == '?') {
                if (lit.length() > 0) {
                    sb.append(Pattern.quote(lit.toString()));
                    lit.setLength(0);
                }
                sb.append(c == '*' ? ".*" : ".");
            } else {
                lit.append(c);
            }
        }
        if (lit.length() > 0) {
            sb.append(Pattern.quote(lit.toString()));
        }
        return Pattern.compile(sb.toString(), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.DOTALL);
    }

    @Override
    public boolean interpret(FileSystemNode node) {
        return pattern.matcher(node.name()).matches() != negate;
    }
}
