package com.vrclassroom.app;

// =============================================================================
// JoinCodeValidator.java — Join code rule shared with the web pages
// =============================================================================
// Java twin of the `join-code` block in vr_classroom.html and student.html.
// Both read the same vectors (join-code.json).
//
// Rule, in order:
//   1. Trim only U+0009..U+000D and U+0020 (String.trim() differs from the
//      JavaScript trim, so neither is used).
//   2. Empty                         -> EMPTY
//   3. Any char not ASCII A-Z a-z 0-9 -> CHARS (tested before case folding)
//   4. Length != 6                   -> LENGTH
//   5. Canonical form: a-z minus 32, with no locale-sensitive call.
// =============================================================================

import java.util.Locale;

public final class JoinCodeValidator {

    public static final int LENGTH = 6;

    public enum Reason { EMPTY, CHARS, LENGTH }

    public static final class Result {
        /** True when the input is a valid join code. */
        public final boolean ok;
        /** Canonical (uppercase) code, null when {@code !ok}. */
        public final String code;
        /** Failure reason, null when {@code ok}. */
        public final Reason reason;

        private Result(boolean ok, String code, Reason reason) {
            this.ok = ok;
            this.code = code;
            this.reason = reason;
        }

        public static Result success(String code) {
            return new Result(true, code, null);
        }

        public static Result failure(Reason reason) {
            return new Result(false, null, reason);
        }
    }

    private JoinCodeValidator() { }

    public static Result validate(String raw) {
        String t = trim(raw);
        if (t.isEmpty()) return Result.failure(Reason.EMPTY);
        for (int i = 0; i < t.length(); i++) {
            if (!isAsciiLetterOrDigit(t.charAt(i))) return Result.failure(Reason.CHARS);
        }
        if (t.length() != LENGTH) return Result.failure(Reason.LENGTH);
        return Result.success(asciiUpper(t));
    }

    /** Trim and uppercase only. Does not validate. */
    public static String canonicalize(String raw) {
        return asciiUpper(trim(raw));
    }

    /** The Jitsi room name is lowercase; the Firebase key is the canonical code. */
    public static String jitsiRoomName(String canonical) {
        return ("vrclassroom_" + canonical).toLowerCase(Locale.ROOT);
    }

    public static int messageResId(Reason r) {
        switch (r) {
            case EMPTY: return R.string.error_room_code_empty;
            case CHARS: return R.string.error_room_code_chars;
            default:    return R.string.error_room_code_length;
        }
    }

    // -------------------------------------------------------------------------

    private static boolean isTrimChar(char c) {
        return (c >= '\t' && c <= '\r') || c == ' ';
    }

    private static String trim(String raw) {
        if (raw == null) return "";
        int start = 0;
        int end = raw.length();
        while (start < end && isTrimChar(raw.charAt(start))) start++;
        while (end > start && isTrimChar(raw.charAt(end - 1))) end--;
        return raw.substring(start, end);
    }

    private static boolean isAsciiLetterOrDigit(char c) {
        return (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9');
    }

    private static String asciiUpper(String s) {
        StringBuilder sb = null;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 'a' && c <= 'z') {
                if (sb == null) sb = new StringBuilder(s);
                sb.setCharAt(i, (char) (c - 32));
            }
        }
        return sb == null ? s : sb.toString();
    }
}
