package com.vrclassroom.app;

import org.junit.Test;
import static org.junit.Assert.*;

/**
 * Unit tests for EmailValidator covering strict validation rules
 * and trusted/educational domain restrictions for both teachers and students.
 */
public class EmailValidatorTest {

    // =========================================================================
    // Valid Emails (Trusted Providers & Educational Institutions)
    // =========================================================================

    @Test
    public void validEmails_trustedProviders_shouldReturnTrue() {
        assertTrue(EmailValidator.isValidEmail("teacher@gmail.com"));
        assertTrue(EmailValidator.isValidEmail("student@outlook.com"));
        assertTrue(EmailValidator.isValidEmail("john.doe@hotmail.com"));
        assertTrue(EmailValidator.isValidEmail("jane_doe@yahoo.com"));
        assertTrue(EmailValidator.isValidEmail("user@icloud.com"));
        assertTrue(EmailValidator.isValidEmail("admin@live.com"));
        assertTrue(EmailValidator.isValidEmail("contact@msn.com"));
    }

    @Test
    public void validEmails_educationalDomains_shouldReturnTrue() {
        assertTrue(EmailValidator.isValidEmail("teacher@school.edu"));
        assertTrue(EmailValidator.isValidEmail("student@university.edu"));
        assertTrue(EmailValidator.isValidEmail("professor.smith@sub.faculty.edu"));
        assertTrue(EmailValidator.isValidEmail("researcher@mit.edu.pk"));
        assertTrue(EmailValidator.isValidEmail("student@ox.ac.uk"));
        assertTrue(EmailValidator.isValidEmail("scholar@iit.ac.in"));
    }

    // =========================================================================
    // Domain Restrictions (Untrusted / Random / Disposable domains must fail)
    // =========================================================================

    @Test
    public void invalidEmails_untrustedDomains_shouldReturnFalse() {
        assertFalse(EmailValidator.isValidEmail("user@example.com"));
        assertFalse(EmailValidator.isValidEmail("user@random-site.net"));
        assertFalse(EmailValidator.isValidEmail("spammer@tempmail.xyz"));
        assertFalse(EmailValidator.isValidEmail("test@fakeaddress.org"));
        assertFalse(EmailValidator.isValidEmail("user@mailinator.com"));
        // But structural format check should still pass
        assertTrue(EmailValidator.isValidEmailFormat("user@example.com"));
        assertFalse(EmailValidator.isAllowedDomain("user@example.com"));
    }

    // =========================================================================
    // Invalid Syntax Formats (must all fail)
    // =========================================================================

    @Test
    public void invalidEmails_nullOrEmpty_shouldReturnFalse() {
        assertFalse(EmailValidator.isValidEmail(null));
        assertFalse(EmailValidator.isValidEmail(""));
        assertFalse(EmailValidator.isValidEmail("   "));
        assertFalse(EmailValidator.isValidEmailFormat(null));
        assertFalse(EmailValidator.isValidEmailFormat(""));
    }

    @Test
    public void invalidEmails_missingAtSign_shouldReturnFalse() {
        assertFalse(EmailValidator.isValidEmail("plainaddress"));
        assertFalse(EmailValidator.isValidEmail("teacher.gmail.com"));
    }

    @Test
    public void invalidEmails_missingLocalPart_shouldReturnFalse() {
        assertFalse(EmailValidator.isValidEmail("@gmail.com"));
        assertFalse(EmailValidator.isValidEmail("@school.edu"));
    }

    @Test
    public void invalidEmails_missingDomainOrTLD_shouldReturnFalse() {
        assertFalse(EmailValidator.isValidEmail("teacher@"));
        assertFalse(EmailValidator.isValidEmail("teacher@gmail"));
        assertFalse(EmailValidator.isValidEmail("student@gmail."));
    }

    @Test
    public void invalidEmails_oneCharTLD_shouldReturnFalse() {
        // TLDs must be at least 2 characters (.c, .x are invalid)
        assertFalse(EmailValidator.isValidEmail("teacher@gmail.c"));
        assertFalse(EmailValidator.isValidEmail("student@school.x"));
    }

    @Test
    public void invalidEmails_consecutiveDots_shouldReturnFalse() {
        assertFalse(EmailValidator.isValidEmail("teacher..name@gmail.com"));
        assertFalse(EmailValidator.isValidEmail("student@gmail..com"));
    }

    @Test
    public void invalidEmails_spaces_shouldReturnFalse() {
        assertFalse(EmailValidator.isValidEmail("teacher name@gmail.com"));
        assertFalse(EmailValidator.isValidEmail("teacher@ gmail.com"));
        assertFalse(EmailValidator.isValidEmail("teacher@gmail .com"));
    }

    @Test
    public void invalidEmails_leadingOrTrailingSpecialChars_shouldReturnFalse() {
        assertFalse(EmailValidator.isValidEmail(".teacher@gmail.com"));
        assertFalse(EmailValidator.isValidEmail("teacher.@gmail.com"));
        assertFalse(EmailValidator.isValidEmail("teacher@gmail.com."));
    }

    @Test
    public void invalidEmails_exceedingMaxLength_shouldReturnFalse() {
        StringBuilder longEmail = new StringBuilder();
        for (int i = 0; i < 245; i++) {
            longEmail.append("a");
        }
        longEmail.append("@gmail.com"); // > 254 characters
        assertFalse(EmailValidator.isValidEmail(longEmail.toString()));
    }
}
