package ua.kpi.shell.server.domain.query;

import java.util.regex.Pattern;
import ua.kpi.shell.server.domain.FileSystemNode;

/** ext = txt | ext LIKE t* | ext != log (розширення без крапки). */
public final class ExtensionExpression implements Expression {
    private final Pattern pattern;
    private final boolean negate;

    public ExtensionExpression(String value, boolean like, boolean negate) {
        String v = value.startsWith(".") ? value.substring(1) : value;
        this.negate = negate;
        this.pattern = like ? NameExpression.globToRegex(v)
                : Pattern.compile(Pattern.quote(v), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }

    @Override
    public boolean interpret(FileSystemNode node) {
        return pattern.matcher(node.extension()).matches() != negate;
    }
}
