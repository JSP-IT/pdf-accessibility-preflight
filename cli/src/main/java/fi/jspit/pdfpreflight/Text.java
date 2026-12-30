package fi.jspit.pdfpreflight;

/** Makes text from a document safe to show on one line. */
final class Text {
    private Text() {}

    /**
     * Replaces control characters, line breaks and characters that change the direction of text, and cuts the text. The
     * reports still escape the result for their own format.
     */
    static String clean(String text, int max) {
        if (text == null) return null;
        StringBuilder out = new StringBuilder();
        text.codePoints().limit(max + 1L).forEach(c -> {
            int type = Character.getType(c);
            boolean unsafe = Character.isISOControl(c) || type == Character.FORMAT || type == Character.LINE_SEPARATOR || type == Character.PARAGRAPH_SEPARATOR
                || type == Character.SURROGATE || type == Character.PRIVATE_USE || type == Character.UNASSIGNED;
            out.appendCodePoint(unsafe ? (Character.isWhitespace(c) ? ' ' : '\uFFFD') : c);
        });
        return out.codePointCount(0, out.length()) > max ? out.substring(0, out.offsetByCodePoints(0, max)) + "…" : out.toString();
    }

    static String clean(String text) {
        return clean(text, 120);
    }

    static boolean blank(String text) {
        return text == null || text.codePoints().allMatch(c -> Character.isWhitespace(c) || Character.isSpaceChar(c) || Character.isISOControl(c) || Character.getType(c) == Character.FORMAT);
    }
}
