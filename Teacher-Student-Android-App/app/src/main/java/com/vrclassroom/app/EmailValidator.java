package com.vrclassroom.app;

// =============================================================================
// EmailValidator.java — Strict Email & Domain Validation Utility
// =============================================================================
// Provides centralized strict email validation across all components.
//
// Validation rules:
//   • RFC 5321 length limits (max 254 chars)
//   • No whitespace, no consecutive dots
//   • Must follow RFC format: user@domain.tld with TLD >= 2 chars
//   • Domain restriction: Only trusted global providers
//     (Gmail, Outlook, Hotmail, Yahoo, iCloud, Live, MSN)
//     or educational institutions (.edu, .edu.*, .ac.*)
//
// Part of: Identity Layer & Teacher Ecosystem
// =============================================================================

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Centralized strict email validation utility with domain restrictions.
 */
public final class EmailValidator {

    /**
     * Strict RFC-compliant email regex pattern.
     */
    private static final Pattern STRICT_EMAIL_PATTERN = Pattern.compile(
            "^[a-zA-Z0-9](?:[a-zA-Z0-9._%+\\-]*[a-zA-Z0-9])?@(?:[a-zA-Z0-9](?:[a-zA-Z0-9\\-]*[a-zA-Z0-9])?\\.)+[a-zA-Z]{2,}$"
    );

    /** Maximum email length per RFC 5321 */
    private static final int MAX_EMAIL_LENGTH = 254;

    /** Set of allowed trusted email domains */
    private static final Set<String> TRUSTED_DOMAINS = Collections.unmodifiableSet(
            new HashSet<>(Arrays.asList(
                    "gmail.com",
                    "outlook.com",
                    "hotmail.com",
                    "yahoo.com",
                    "icloud.com",
                    "live.com",
                    "msn.com"
            ))
    );

    // Prevent instantiation
    private EmailValidator() {}

    /**
     * Validates the structural syntax of an email address.
     *
     * @param email the email string to test
     * @return {@code true} if structural syntax is valid, {@code false} otherwise
     */
    public static boolean isValidEmailFormat(String email) {
        if (email == null) {
            return false;
        }

        String trimmed = email.trim();

        if (trimmed.isEmpty() || trimmed.length() > MAX_EMAIL_LENGTH) {
            return false;
        }

        if (trimmed.contains(" ") || trimmed.contains("..")) {
            return false;
        }

        return STRICT_EMAIL_PATTERN.matcher(trimmed).matches();
    }

    /**
     * Verifies that the email belongs to an allowed trusted provider or an educational domain.
     * Allowed:
     *   - Trusted providers: gmail.com, outlook.com, hotmail.com, yahoo.com, icloud.com, live.com, msn.com
     *   - Educational domains: .edu, .edu.*, .ac.*
     *
     * @param email the email string to test
     * @return {@code true} if domain is allowed, {@code false} otherwise
     */
    public static boolean isAllowedDomain(String email) {
        if (email == null) {
            return false;
        }

        String trimmed = email.trim().toLowerCase(Locale.ROOT);
        int atIdx = trimmed.lastIndexOf('@');
        if (atIdx == -1 || atIdx == trimmed.length() - 1) {
            return false;
        }

        String domain = trimmed.substring(atIdx + 1);

        // Check trusted provider list
        if (TRUSTED_DOMAINS.contains(domain)) {
            return true;
        }

        // Check educational domains (.edu, .edu.pk, .ac.uk, etc.)
        if (domain.equals("edu")
                || domain.endsWith(".edu")
                || domain.matches("^[a-z0-9.-]+\\.edu\\.[a-z]{2,}$")
                || domain.matches("^[a-z0-9.-]+\\.ac\\.[a-z]{2,}$")) {
            return true;
        }

        return false;
    }

    /**
     * Validates both structural syntax and domain allowance.
     *
     * @param email the email string to validate
     * @return {@code true} if the email is valid and allowed, {@code false} otherwise
     */
    public static boolean isValidEmail(String email) {
        return isValidEmailFormat(email) && isAllowedDomain(email);
    }
}
