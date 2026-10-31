package com.vrclassroom.app;

import org.junit.Test;
import static org.junit.Assert.*;

/**
 * Unit tests for EmailValidator covering strict validation rules
 * for both teacher and student email inputs.
 */
public class EmailValidatorTest {

    // =========================================================================
    // Valid Emails (should all pass)
    // =========================================================================

    @Test
    public void validEmails_standardFormats_shouldReturnTrue() {
        assertTrue(EmailValidator.isValidEmail("teacher@school.edu"));
        assertTrue(EmailValidator.isValidEmail("student@university.edu"));
        assertTrue(EmailValidator.isValidEmail("john.doe@example.com"));
        assertTrue(EmailValidator.isValidEmail("jane_doe@test-domain.org"));
        assertTrue(EmailValidator.isValidEmail("student+tag@domain.co.uk"));
        assertTrue(EmailValidator.isValidEmail("professor.smith@sub.faculty.edu"));
        assertTrue(EmailValidator.isValidEmail("user123@domain123.net"));
        assertTrue(EmailValidator.isValidEmail("admin%filter@school.org"));
    }

    // =========================================================================
    // Invalid Emails (must all fail)
    // =========================================================================

    @Test
    public void invalidEmails_nullOrEmpty_shouldReturnFalse() {
        assertFalse(EmailValidator.isValidEmail(null));
        assertFalse(EmailValidator.isValidEmail(""));
        assertFalse(EmailValidator.isValidEmail("   "));
    }

    @Test
    public void invalidEmails_missingAtSign_shouldReturnFalse() {
        assertFalse(EmailValidator.isValidEmail("plainaddress"));
        assertFalse(EmailValidator.isValidEmail("teacher.school.edu"));
    }

    @Test
    public void invalidEmails_missingLocalPart_shouldReturnFalse() {
        assertFalse(EmailValidator.isValidEmail("@school.edu"));
        assertFalse(EmailValidator.isValidEmail("@domain.com"));
    }

    @Test
    public void invalidEmails_missingDomainOrTLD_shouldReturnFalse() {
        assertFalse(EmailValidator.isValidEmail("teacher@"));
        assertFalse(EmailValidator.isValidEmail("teacher@domain"));
        assertFalse(EmailValidator.isValidEmail("student@domain."));
    }

    @Test
    public void invalidEmails_oneCharTLD_shouldReturnFalse() {
        // TLDs must be at least 2 characters (.c, .x are invalid)
        assertFalse(EmailValidator.isValidEmail("teacher@domain.c"));
        assertFalse(EmailValidator.isValidEmail("student@school.x"));
    }

    @Test
    public void invalidEmails_consecutiveDots_shouldReturnFalse() {
        assertFalse(EmailValidator.isValidEmail("teacher..name@domain.com"));
        assertFalse(EmailValidator.isValidEmail("student@domain..com"));
    }

    @Test
    public void invalidEmails_spaces_shouldReturnFalse() {
        assertFalse(EmailValidator.isValidEmail("teacher name@school.edu"));
        assertFalse(EmailValidator.isValidEmail("teacher@ school.edu"));
        assertFalse(EmailValidator.isValidEmail("teacher@school .edu"));
    }

    @Test
    public void invalidEmails_leadingOrTrailingSpecialChars_shouldReturnFalse() {
        assertFalse(EmailValidator.isValidEmail(".teacher@school.edu"));
        assertFalse(EmailValidator.isValidEmail("teacher.@school.edu"));
        assertFalse(EmailValidator.isValidEmail("teacher@school.edu."));
    }

    @Test
    public void invalidEmails_exceedingMaxLength_shouldReturnFalse() {
        StringBuilder longEmail = new StringBuilder();
        for (int i = 0; i < 245; i++) {
            longEmail.append("a");
        }
        longEmail.append("@domain.com"); // > 254 characters
        assertFalse(EmailValidator.isValidEmail(longEmail.toString()));
    }
}

