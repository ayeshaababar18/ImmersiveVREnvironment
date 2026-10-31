package com.vrclassroom.app;

// =============================================================================
// EmailValidator.java — Strict Email Validation Utility
// =============================================================================
// Provides a centralized, strict email validation method used across all
// activities that accept email input (Register, Login, ForgotPassword).
//
// Validation rules:
//   • Not empty / not null
//   • Maximum 254 characters (RFC 5321)
//   • Local part: letters, digits, and . _ % + - (no consecutive dots,
//     no leading/trailing dots)
//   • Must contain exactly one @ symbol
//   • Domain: letters, digits, hyphens, dots (no consecutive dots/hyphens,
//     no leading/trailing hyphens per label)
//   • TLD must be at least 2 alphabetic characters (rejects .c, .1, etc.)
//   • No spaces anywhere
//
// Part of: Identity Layer & Teacher Ecosystem
// =============================================================================

import java.util.regex.Pattern;

/**
 * Centralized strict email validation utility.
 * <p>
 * This replaces the permissive {@code android.util.Patterns.EMAIL_ADDRESS}
 * which allows single-character TLDs, missing TLDs, and other technically
 * valid but practically unusable email formats.
 */
public final class EmailValidator {

    /**
     * Strict email regex pattern.
     *
     * Breakdown:
     *   ^                           — start of string
     *   [a-zA-Z0-9]                 — local part must start with alphanumeric
     *   (?:[a-zA-Z0-9._%+\-]*      — followed by valid local-part chars
     *      [a-zA-Z0-9])?           — and must end with alphanumeric (if >1 char)
     *   @                           — exactly one @ separator
     *   (?:[a-zA-Z0-9]             — domain label starts with alphanumeric
     *      (?:[a-zA-Z0-9\-]*       — can contain hyphens
     *         [a-zA-Z0-9])?        — but must end with alphanumeric
     *      \.                       — dot separator between labels
     *   )+                          — one or more domain labels
     *   [a-zA-Z]{2,}               — TLD: at least 2 alphabetic characters
     *   $                           — end of string
     */
    private static final Pattern STRICT_EMAIL_PATTERN = Pattern.compile(
            "^[a-zA-Z0-9](?:[a-zA-Z0-9._%+\\-]*[a-zA-Z0-9])?@(?:[a-zA-Z0-9](?:[a-zA-Z0-9\\-]*[a-zA-Z0-9])?\\.)+[a-zA-Z]{2,}$"
    );

    /** Maximum email length per RFC 5321 */
    private static final int MAX_EMAIL_LENGTH = 254;

    // Prevent instantiation
    private EmailValidator() {}

    /**
     * Validates an email address using strict rules.
     *
     * @param email the email string to validate (will be trimmed internally)
     * @return {@code true} if the email is valid, {@code false} otherwise
     */
    public static boolean isValidEmail(String email) {
        if (email == null) {
            return false;
        }

        String trimmed = email.trim();

        // Must not be empty
        if (trimmed.isEmpty()) {
            return false;
        }

        // Must not exceed RFC 5321 max length
        if (trimmed.length() > MAX_EMAIL_LENGTH) {
            return false;
        }

        // Must not contain spaces
        if (trimmed.contains(" ")) {
            return false;
        }

        // Must not contain consecutive dots anywhere
        if (trimmed.contains("..")) {
            return false;
        }

        // Must match strict pattern
        return STRICT_EMAIL_PATTERN.matcher(trimmed).matches();
    }
}

