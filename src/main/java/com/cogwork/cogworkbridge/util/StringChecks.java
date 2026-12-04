package com.cogwork.cogworkbridge.util;

public final class StringChecks {
    private StringChecks() { }

    /** Equivalent to String.isBlank() without requiring Java 11. */
    public static boolean isBlank(String value) {
        for (int offset = 0; offset < value.length();) {
            int codePoint = value.codePointAt(offset);
            if (!Character.isWhitespace(codePoint)) return false;
            offset += Character.charCount(codePoint);
        }
        return true;
    }
}
