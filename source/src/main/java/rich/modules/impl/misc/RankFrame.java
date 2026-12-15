package rich.modules.impl.misc;

/** Examine the flattened text so formatting boundaries inside a prefix do not matter. */
final class RankFrame {
    private RankFrame() {}

    static boolean wraps(CharSequence text, int start, int end) {
        int opening = -1;
        while (start > 0) {
            int cp = Character.codePointBefore(text, start);
            if (!decoration(cp)) break;
            if (frame(cp)) { opening = cp; break; }
            start -= Character.charCount(cp);
        }
        if (opening < 0) return false;
        while (end < text.length()) {
            int cp = Character.codePointAt(text, end);
            if (!decoration(cp)) break;
            if (frame(cp)) {
                if (opening == '>' && cp == '<') return true;
                return Character.getType(opening) != Character.END_PUNCTUATION
                        && Character.getType(cp) != Character.START_PUNCTUATION
                        && "»›❯⟫>".indexOf(opening) < 0 && "«‹❮⟪<".indexOf(cp) < 0;
            }
            end += Character.charCount(cp);
        }
        return false;
    }

    private static boolean frame(int cp) {
        return Character.getType(cp) == Character.START_PUNCTUATION
                || Character.getType(cp) == Character.END_PUNCTUATION
                || "<>«»‹›❮❯⟪⟫".indexOf(cp) >= 0;
    }

    private static boolean decoration(int cp) {
        if (frame(cp) || Character.isSpaceChar(cp)) return true;
        return switch (Character.getType(cp)) {
            case Character.FORMAT, Character.NON_SPACING_MARK, Character.OTHER_SYMBOL,
                 Character.CURRENCY_SYMBOL, Character.MATH_SYMBOL, Character.MODIFIER_SYMBOL -> true;
            default -> cp == '*' || cp == '|';
        };
    }
}
