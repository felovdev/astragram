package com.astragram.core.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Small, dependency-free Markdown subset used by notes and chat export.
 *
 * <p>Supported blocks: headings, fenced code, block quotes, ordered/unordered lists and check
 * items. Supported inline markup: code, links, bold, italic and strikethrough. Everything that is
 * not recognised stays literal. HTML output is escaped, so untrusted notes can be rendered safely.
 * </p>
 */
public final class MarkdownLite {

    public enum Type {
        TEXT,
        BOLD,
        ITALIC,
        STRIKE,
        CODE,
        LINK,
        HEADING,
        QUOTE,
        LIST_ITEM,
        CHECK_ITEM
    }

    /** A semantic span. {@code start}/{@code end} are character offsets into the source string. */
    public static final class Span {
        public Type type;
        public int start;
        public int end;
        /** Link target for {@link Type#LINK}; {@code null} otherwise. */
        public String url;
        /** Heading level (1..6), list depth, or {@code 1}/{@code 0} for a checked/unchecked item. */
        public int level;

        public Span() {
            this(Type.TEXT, 0, 0, null, 0);
        }

        public Span(Type type, int start, int end) {
            this(type, start, end, null, 0);
        }

        public Span(Type type, int start, int end, String url, int level) {
            this.type = type;
            this.start = start;
            this.end = end;
            this.url = url;
            this.level = level;
        }

        public int length() {
            return Math.max(0, end - start);
        }

        @Override
        public String toString() {
            return type + "[" + start + ".." + end + "]" + (url == null ? "" : "(" + url + ")");
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }
            if (!(o instanceof Span)) {
                return false;
            }
            Span other = (Span) o;
            return type == other.type && start == other.start && end == other.end && level == other.level
                    && (url == null ? other.url == null : url.equals(other.url));
        }

        @Override
        public int hashCode() {
            int result = type.hashCode();
            result = 31 * result + start;
            result = 31 * result + end;
            result = 31 * result + level;
            result = 31 * result + (url == null ? 0 : url.hashCode());
            return result;
        }
    }

    private MarkdownLite() {
    }

    /**
     * Parses the document into ordered semantic spans. Block spans (heading/list/quote) may contain
     * nested inline spans, so consumers should treat the result as a document order, not as a flat
     * non-overlapping list.
     */
    public static List<Span> parse(String markdown) {
        List<Span> spans = new ArrayList<>();
        if (markdown == null || markdown.isEmpty()) {
            return spans;
        }
        String source = markdown.replace("\r\n", "\n").replace('\r', '\n');
        int length = source.length();
        int pos = 0;
        while (pos < length) {
            int lineEnd = source.indexOf('\n', pos);
            if (lineEnd < 0) {
                lineEnd = length;
            }
            String line = source.substring(pos, lineEnd);
            String trimmed = line.trim();

            if (trimmed.startsWith("```")) {
                int fenceStart = pos;
                int openLineEnd = lineEnd;
                int search = openLineEnd < length ? openLineEnd + 1 : length;
                int closeLineStart = -1;
                int closeLineEnd = length;
                while (search <= length) {
                    int nextEnd = source.indexOf('\n', search);
                    if (nextEnd < 0) {
                        nextEnd = length;
                    }
                    String candidate = source.substring(search, nextEnd).trim();
                    if (candidate.startsWith("```")) {
                        closeLineStart = search;
                        closeLineEnd = nextEnd;
                        break;
                    }
                    if (nextEnd >= length) {
                        break;
                    }
                    search = nextEnd + 1;
                }
                int contentStart = openLineEnd < length ? openLineEnd + 1 : length;
                int contentEnd = closeLineStart >= 0 ? closeLineStart : length;
                while (contentEnd > contentStart && source.charAt(contentEnd - 1) == '\n') {
                    contentEnd--;
                }
                if (contentEnd >= contentStart) {
                    spans.add(new Span(Type.CODE, contentStart, contentEnd, null, 0));
                }
                pos = closeLineStart >= 0 ? (closeLineEnd < length ? closeLineEnd + 1 : length) : length;
                if (fenceStart == pos) {
                    break;
                }
                continue;
            }

            int leading = leadingSpaces(line);
            String body = line.substring(leading);

            java.util.regex.Matcher heading = HEADING.matcher(body);
            if (heading.matches()) {
                int markerEnd = leading + heading.end(1);
                int contentStart = pos + markerEnd;
                while (contentStart < lineEnd && Character.isWhitespace(source.charAt(contentStart))) {
                    contentStart++;
                }
                spans.add(new Span(Type.HEADING, contentStart, lineEnd, null, heading.group(1).length()));
                pos = lineEnd + 1;
                continue;
            }

            java.util.regex.Matcher check = CHECK_ITEM.matcher(line);
            if (check.lookingAt()) {
                boolean checked = !" ".equals(check.group(1));
                int contentStart = pos + check.end();
                spans.add(new Span(Type.CHECK_ITEM, contentStart, lineEnd, null, checked ? 1 : 0));
                pos = lineEnd + 1;
                continue;
            }

            java.util.regex.Matcher quote = QUOTE.matcher(line);
            if (quote.lookingAt()) {
                int contentStart = pos + quote.end();
                spans.add(new Span(Type.QUOTE, contentStart, lineEnd, null, 0));
                parseInline(source, contentStart, lineEnd, spans, false);
                pos = lineEnd + 1;
                continue;
            }

            java.util.regex.Matcher list = LIST_ITEM.matcher(line);
            if (list.lookingAt()) {
                int contentStart = pos + list.end();
                int depth = leading / 2;
                spans.add(new Span(Type.LIST_ITEM, contentStart, lineEnd, null, depth));
                parseInline(source, contentStart, lineEnd, spans, false);
                pos = lineEnd + 1;
                continue;
            }

            parseInline(source, pos, lineEnd, spans, true);
            pos = lineEnd + 1;
        }
        return spans;
    }

    private static final java.util.regex.Pattern HEADING =
            java.util.regex.Pattern.compile("^(#{1,6})\\s+(.*)$");
    private static final java.util.regex.Pattern CHECK_ITEM =
            java.util.regex.Pattern.compile("^\\s*[-*+]\\s+\\[([ xX])\\]\\s+");
    private static final java.util.regex.Pattern QUOTE =
            java.util.regex.Pattern.compile("^\\s{0,3}>\\s?");
    private static final java.util.regex.Pattern LIST_ITEM =
            java.util.regex.Pattern.compile("^(\\s*)(?:[-*+]|\\d{1,3}[.)])\\s+");

    private static void parseInline(String source, int start, int end, List<Span> out) {
        parseInline(source, start, end, out, true);
    }

    private static void parseInline(String source, int start, int end, List<Span> out,
                                    boolean emitText) {
        int i = start;
        int textStart = start;
        while (i < end) {
            char c = source.charAt(i);
            if (c == '\\' && i + 1 < end) {
                i += 2;
                continue;
            }
            if (c == '`') {
                int run = runLength(source, i, end, '`');
                int close = findRun(source, i + run, end, '`', run);
                if (close > i + run) {
                    if (emitText && i > textStart) {
                        out.add(new Span(Type.TEXT, textStart, i));
                    }
                    out.add(new Span(Type.CODE, i + run, close));
                    i = close + run;
                    textStart = i;
                    continue;
                }
            }
            if (c == '[') {
                int closeBracket = source.indexOf(']', i + 1);
                if (closeBracket > i && closeBracket + 1 < end && source.charAt(closeBracket + 1) == '(') {
                    int closeParen = source.indexOf(')', closeBracket + 2);
                    if (closeParen > closeBracket + 1 && closeParen < end) {
                        String url = source.substring(closeBracket + 2, closeParen).trim();
                        if (emitText && i > textStart) {
                            out.add(new Span(Type.TEXT, textStart, i));
                        }
                        out.add(new Span(Type.LINK, i + 1, closeBracket, url, 0));
                        i = closeParen + 1;
                        textStart = i;
                        continue;
                    }
                }
            }
            if (c == '*' || c == '_' || c == '~') {
                int run = runLength(source, i, end, c);
                if (run > 2) {
                    run = 2;
                }
                if (run == 2) {
                    int close = findRun(source, i + 2, end, c, 2);
                    if (close > i + 2) {
                        Type type = c == '~' ? Type.STRIKE : Type.BOLD;
                        if (emitText && i > textStart) {
                            out.add(new Span(Type.TEXT, textStart, i));
                        }
                        out.add(new Span(type, i + 2, close));
                        i = close + 2;
                        textStart = i;
                        continue;
                    }
                }
                if (c != '~' && isItalicBoundary(source, i, end)) {
                    int close = findRun(source, i + 1, end, c, 1);
                    if (close > i + 1) {
                        if (emitText && i > textStart) {
                            out.add(new Span(Type.TEXT, textStart, i));
                        }
                        out.add(new Span(Type.ITALIC, i + 1, close));
                        i = close + 1;
                        textStart = i;
                        continue;
                    }
                }
            }
            i++;
        }
        if (emitText && end > textStart) {
            out.add(new Span(Type.TEXT, textStart, end));
        }
    }

    private static boolean isItalicBoundary(String source, int index, int end) {
        if (source.charAt(index) == '_') {
            boolean leftWord = index > 0 && Character.isLetterOrDigit(source.charAt(index - 1));
            boolean rightWord = index + 1 < end && Character.isLetterOrDigit(source.charAt(index + 1));
            return !(leftWord && rightWord);
        }
        return true;
    }

    private static int runLength(String source, int start, int end, char c) {
        int count = 0;
        while (start + count < end && source.charAt(start + count) == c) {
            count++;
        }
        return count;
    }

    private static int findRun(String source, int start, int end, char c, int run) {
        int i = start;
        while (i < end) {
            if (source.charAt(i) == c) {
                int found = runLength(source, i, end, c);
                if (found >= run) {
                    return i;
                }
                i += found;
            } else {
                i++;
            }
        }
        return -1;
    }

    private static int leadingSpaces(String line) {
        int count = 0;
        while (count < line.length() && line.charAt(count) == ' ') {
            count++;
        }
        return count;
    }

    /** Renders the document as escaped HTML. */
    public static String toHtml(String markdown) {
        if (markdown == null || markdown.isEmpty()) {
            return "";
        }
        String source = markdown.replace("\r\n", "\n").replace('\r', '\n');
        String[] lines = source.split("\n", -1);
        StringBuilder html = new StringBuilder(source.length() + 32);
        boolean listOpen = false;
        boolean ordered = false;
        int codeFence = -1;
        StringBuilder code = new StringBuilder();

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            String trimmed = line.trim();
            if (codeFence >= 0) {
                if (trimmed.startsWith("```")) {
                    html.append("<pre><code>").append(Strings.escapeHtml(code.toString()))
                            .append("</code></pre>\n");
                    code.setLength(0);
                    codeFence = -1;
                } else {
                    if (code.length() > 0) {
                        code.append('\n');
                    }
                    code.append(line);
                }
                continue;
            }
            if (trimmed.startsWith("```")) {
                closeList(html, listOpen, ordered);
                listOpen = false;
                codeFence = i;
                continue;
            }
            if (trimmed.isEmpty()) {
                closeList(html, listOpen, ordered);
                listOpen = false;
                html.append('\n');
                continue;
            }
            int leading = leadingSpaces(line);
            String body = line.substring(leading);

            java.util.regex.Matcher heading = HEADING.matcher(body);
            if (heading.matches()) {
                closeList(html, listOpen, ordered);
                listOpen = false;
                int level = Math.max(1, Math.min(6, heading.group(1).length()));
                html.append("<h").append(level).append('>')
                        .append(renderInline(heading.group(2))).append("</h").append(level).append(">\n");
                continue;
            }

            java.util.regex.Matcher check = CHECK_ITEM.matcher(line);
            if (check.lookingAt()) {
                if (!listOpen || ordered) {
                    closeList(html, listOpen, ordered);
                    html.append("<ul>\n");
                    listOpen = true;
                    ordered = false;
                }
                boolean checked = !" ".equals(check.group(1));
                html.append("<li class=\"task\"><input type=\"checkbox\" disabled")
                        .append(checked ? " checked" : "").append("> ")
                        .append(renderInline(line.substring(check.end()))).append("</li>\n");
                continue;
            }

            java.util.regex.Matcher quote = QUOTE.matcher(line);
            if (quote.lookingAt()) {
                closeList(html, listOpen, ordered);
                listOpen = false;
                html.append("<blockquote>").append(renderInline(line.substring(quote.end())))
                        .append("</blockquote>\n");
                continue;
            }

            java.util.regex.Matcher list = LIST_ITEM.matcher(line);
            if (list.lookingAt()) {
                boolean isOrdered = Character.isDigit(body.charAt(0));
                if (!listOpen || ordered != isOrdered) {
                    closeList(html, listOpen, ordered);
                    html.append(isOrdered ? "<ol>\n" : "<ul>\n");
                    listOpen = true;
                    ordered = isOrdered;
                }
                html.append("<li>").append(renderInline(line.substring(list.end())))
                        .append("</li>\n");
                continue;
            }

            closeList(html, listOpen, ordered);
            listOpen = false;
            html.append(renderInline(line)).append('\n');
        }
        if (codeFence >= 0) {
            html.append("<pre><code>").append(Strings.escapeHtml(code.toString()))
                    .append("</code></pre>\n");
        }
        closeList(html, listOpen, ordered);
        while (html.length() > 0 && html.charAt(html.length() - 1) == '\n') {
            html.setLength(html.length() - 1);
        }
        return html.toString();
    }

    private static void closeList(StringBuilder html, boolean open, boolean ordered) {
        if (open) {
            html.append(ordered ? "</ol>\n" : "</ul>\n");
        }
    }

    private static String renderInline(String text) {
        StringBuilder out = new StringBuilder(text.length());
        renderInline(text, 0, text.length(), out);
        return out.toString();
    }

    private static void renderInline(String text, int start, int end, StringBuilder out) {
        int i = start;
        while (i < end) {
            char c = text.charAt(i);
            if (c == '\\' && i + 1 < end) {
                out.append(Strings.escapeHtml(String.valueOf(text.charAt(i + 1))));
                i += 2;
                continue;
            }
            if (c == '`') {
                int run = Math.min(2, runLength(text, i, end, '`'));
                int close = findRun(text, i + run, end, '`', run);
                if (close > i + run) {
                    out.append("<code>").append(Strings.escapeHtml(text.substring(i + run, close)))
                            .append("</code>");
                    i = close + run;
                    continue;
                }
            }
            if (c == '[') {
                int closeBracket = text.indexOf(']', i + 1);
                if (closeBracket > i && closeBracket + 1 < end && text.charAt(closeBracket + 1) == '(') {
                    int closeParen = text.indexOf(')', closeBracket + 2);
                    if (closeParen > closeBracket + 1 && closeParen < end) {
                        String label = text.substring(i + 1, closeBracket);
                        String url = text.substring(closeBracket + 2, closeParen).trim();
                        out.append("<a href=\"").append(Strings.escapeHtml(url)).append("\">");
                        renderInline(label, 0, label.length(), out);
                        out.append("</a>");
                        i = closeParen + 1;
                        continue;
                    }
                }
            }
            if (c == '*' || c == '_' || c == '~') {
                int run = Math.min(2, runLength(text, i, end, c));
                if (run == 2) {
                    int close = findRun(text, i + 2, end, c, 2);
                    if (close > i + 2) {
                        String tag = c == '~' ? "del" : "strong";
                        out.append('<').append(tag).append('>');
                        renderInline(text, i + 2, close, out);
                        out.append("</").append(tag).append('>');
                        i = close + 2;
                        continue;
                    }
                }
                if (c != '~' && isItalicBoundary(text, i, end)) {
                    int close = findRun(text, i + 1, end, c, 1);
                    if (close > i + 1) {
                        out.append("<em>");
                        renderInline(text, i + 1, close, out);
                        out.append("</em>");
                        i = close + 1;
                        continue;
                    }
                }
            }
            out.append(Strings.escapeHtml(String.valueOf(c)));
            i++;
        }
    }

    /** Markdown with all markup removed; line structure is preserved. */
    public static String toPlainText(String markdown) {
        if (markdown == null || markdown.isEmpty()) {
            return "";
        }
        String source = markdown.replace("\r\n", "\n").replace('\r', '\n');
        String[] lines = source.split("\n", -1);
        List<String> rendered = new ArrayList<>();
        int codeFence = -1;
        for (String line : lines) {
            String trimmed = line.trim();
            if (codeFence >= 0) {
                if (trimmed.startsWith("```")) {
                    codeFence = -1;
                } else {
                    rendered.add(line);
                }
                continue;
            }
            if (trimmed.startsWith("```")) {
                codeFence = 0;
                continue;
            }
            int leading = leadingSpaces(line);
            String body = line.substring(leading);
            java.util.regex.Matcher heading = HEADING.matcher(body);
            if (heading.matches()) {
                rendered.add(plainInline(heading.group(2)));
                continue;
            }
            java.util.regex.Matcher check = CHECK_ITEM.matcher(line);
            if (check.lookingAt()) {
                rendered.add(plainInline(line.substring(check.end())));
                continue;
            }
            java.util.regex.Matcher quote = QUOTE.matcher(line);
            if (quote.lookingAt()) {
                rendered.add(plainInline(line.substring(quote.end())));
                continue;
            }
            java.util.regex.Matcher list = LIST_ITEM.matcher(line);
            if (list.lookingAt()) {
                rendered.add(plainInline(line.substring(list.end())));
                continue;
            }
            rendered.add(plainInline(line));
        }
        while (!rendered.isEmpty() && rendered.get(rendered.size() - 1).isEmpty()) {
            rendered.remove(rendered.size() - 1);
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < rendered.size(); i++) {
            if (i > 0) {
                out.append('\n');
            }
            out.append(rendered.get(i));
        }
        return out.toString();
    }

    private static String plainInline(String text) {
        StringBuilder out = new StringBuilder(text.length());
        int i = 0;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == '\\' && i + 1 < text.length()) {
                out.append(text.charAt(i + 1));
                i += 2;
                continue;
            }
            if (c == '`') {
                int run = Math.min(2, runLength(text, i, text.length(), '`'));
                int close = findRun(text, i + run, text.length(), '`', run);
                if (close > i + run) {
                    out.append(text, i + run, close);
                    i = close + run;
                    continue;
                }
            }
            if (c == '[') {
                int closeBracket = text.indexOf(']', i + 1);
                if (closeBracket > i && closeBracket + 1 < text.length()
                        && text.charAt(closeBracket + 1) == '(') {
                    int closeParen = text.indexOf(')', closeBracket + 2);
                    if (closeParen > closeBracket + 1) {
                        out.append(plainInline(text.substring(i + 1, closeBracket)));
                        i = closeParen + 1;
                        continue;
                    }
                }
            }
            if (c == '*' || c == '_' || c == '~') {
                int run = Math.min(2, runLength(text, i, text.length(), c));
                if (run == 2) {
                    int close = findRun(text, i + 2, text.length(), c, 2);
                    if (close > i + 2) {
                        out.append(plainInline(text.substring(i + 2, close)));
                        i = close + 2;
                        continue;
                    }
                }
                if (c != '~' && isItalicBoundary(text, i, text.length())) {
                    int close = findRun(text, i + 1, text.length(), c, 1);
                    if (close > i + 1) {
                        out.append(plainInline(text.substring(i + 1, close)));
                        i = close + 1;
                        continue;
                    }
                }
            }
            out.append(c);
            i++;
        }
        return out.toString();
    }

    /** Number of letter/digit words in the plain-text rendering. */
    public static int wordCount(String markdown) {
        String plain = toPlainText(markdown);
        if (plain.isEmpty()) {
            return 0;
        }
        int count = 0;
        boolean inWord = false;
        for (int i = 0; i < plain.length(); i++) {
            char c = plain.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                if (!inWord) {
                    count++;
                    inWord = true;
                }
            } else if (c != '\'' && c != '\u2019') {
                inWord = false;
            }
        }
        return count;
    }

    /** Lower-cased plain text, handy for search. */
    public static String plainTextLower(String markdown) {
        return toPlainText(markdown).toLowerCase(Locale.ROOT);
    }
}
