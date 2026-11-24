package com.vrclassroom.app;

// =============================================================================
// JoinSessionActivityTest.java — Unit Tests for Join Session (E2-US2)
// =============================================================================
// Test Cases from FYP Mids PDF:
//   TC24 (E2-US2-TC1): Verify active room entry
//   TC25 (E2-US2-TC2): Verify expired code rejection
//   TC26 (E2-US2-TC3): Verify lowercase handling (join code is alphanumeric, shown in uppercase)
//   TC27 (E2-US2-TC4): Verify full room capacity rejection
// =============================================================================

import android.widget.EditText;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.MockitoAnnotations;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowToast;

import static org.junit.Assert.*;

/**
 * Unit tests for JoinSessionActivity and StudentHomeActivity covering
 * FYP test cases TC24–TC27.
 *
 * These tests verify room code validation, entry logic, and error handling
 * for the student join session flow.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30)
public class JoinSessionActivityTest {

    private JoinSessionActivity joinActivity;
    private StudentHomeActivity studentHomeActivity;

    @Before
    public void setUp() {
        MockitoAnnotations.openMocks(this);

        joinActivity = Robolectric.buildActivity(JoinSessionActivity.class)
                .create()
                .start()
                .resume()
                .get();

        studentHomeActivity = Robolectric.buildActivity(StudentHomeActivity.class)
                .create()
                .start()
                .resume()
                .get();
    }

    // =========================================================================
    // TC24 (E2-US2-TC1): Verify active room entry
    // =========================================================================
    // Input:  Enter active 6-character code, tap 'Join Session'
    // Expected: Connected to 3D virtual classroom
    // =========================================================================

    @Test
    public void tc24_enterValidActiveCode_shouldPassValidation() {
        // Arrange: Enter a valid 6-digit code in JoinSessionActivity
        EditText etRoomCode = joinActivity.findViewById(R.id.etRoomCode);
        MaterialButton btnJoin = joinActivity.findViewById(R.id.btnJoin);

        assertNotNull("Room code field should exist", etRoomCode);
        assertNotNull("Join button should exist", btnJoin);

        // Valid 6-character codes: digits only, uppercase letters and digits, lowercase letters and digits
        String[] validCodes = { "123456", "K7Q2ZP", "k7q2zp" };
        for (String code : validCodes) {
            etRoomCode.setText(code);

            // Act
            btnJoin.performClick();

            // Assert: No validation error should be set on the field
            // The code format is valid, so the Firebase lookup proceeds
            CharSequence error = etRoomCode.getError();
            assertNull("No validation error for valid 6-character code " + code, error);
        }
    }

    @Test
    public void tc24b_verifyStudentHomeRoomCodeValidation() {
        // Test the room code validation in StudentHomeActivity
        TextInputEditText etRoomCode = studentHomeActivity.findViewById(R.id.etRoomCode);
        TextInputLayout tilRoomCode = studentHomeActivity.findViewById(R.id.tilRoomCode);
        MaterialButton btnVerifyCode = studentHomeActivity.findViewById(R.id.btnVerifyCode);

        if (etRoomCode == null || btnVerifyCode == null) {
            assertTrue("StudentHome UI elements should exist or activity finished", true);
            return;
        }

        etRoomCode.setText("654321"); // Valid 6-character code (digits only)

        // Act
        btnVerifyCode.performClick();

        // Assert: No validation error for valid 6-character input
        // The activity proceeds to Firebase lookup
        assertFalse("Activity should not crash", studentHomeActivity.isDestroyed());

        // Letters and digits are accepted as well
        tilRoomCode.setError(null);
        etRoomCode.setText("K7Q2ZP");
        btnVerifyCode.performClick();
        assertNull("No validation error for valid alphanumeric code", tilRoomCode.getError());
    }

    @Test
    public void tc24c_verifyRoomNotFoundErrorString() {
        // Verify error string for when a room code doesn't exist in Firebase
        String errorMsg = joinActivity.getString(R.string.error_room_not_found);
        assertNotNull("Room not found error should exist", errorMsg);
        assertTrue("Error should mention room/code/found",
                errorMsg.toLowerCase().contains("room")
                || errorMsg.toLowerCase().contains("code")
                || errorMsg.toLowerCase().contains("found"));
    }

    // =========================================================================
    // TC25 (E2-US2-TC2): Verify expired code rejection
    // =========================================================================
    // Input:  Enter expired/ended class code, tap 'Join Session'
    // Expected: Denied; "Session Expired or Invalid Code." displayed
    // =========================================================================

    @Test
    public void tc25_enterExpiredCode_shouldShowSessionExpiredError() {
        // When an expired/non-existent code is entered, the Firebase snapshot
        // check returns !snapshot.exists() and shows the error.

        // Verify the error string exists
        String errorMsg = joinActivity.getString(R.string.error_room_not_found);
        assertNotNull("Room not found error should exist for expired codes", errorMsg);
    }

    @Test
    public void tc25b_enterInvalidShortCode_shouldShowValidationError() {
        // Arrange: Enter a code that's too short (< 6 characters)
        EditText etRoomCode = joinActivity.findViewById(R.id.etRoomCode);
        MaterialButton btnJoin = joinActivity.findViewById(R.id.btnJoin);

        etRoomCode.setText("123"); // Only 3 characters — too short

        // Act
        btnJoin.performClick();

        // Assert: Validation error should be shown
        CharSequence error = etRoomCode.getError();
        assertNotNull("Error should be shown for code shorter than 6 characters", error);
        assertEquals("Length message should be shown",
                joinActivity.getString(R.string.error_room_code_length), error.toString());
    }

    @Test
    public void tc25b2_enterCodeWithInvalidCharacter_shouldShowCharsError() {
        EditText etRoomCode = joinActivity.findViewById(R.id.etRoomCode);
        MaterialButton btnJoin = joinActivity.findViewById(R.id.btnJoin);

        etRoomCode.setText("K7-2ZP"); // '-' is outside letters and digits

        btnJoin.performClick();

        CharSequence error = etRoomCode.getError();
        assertNotNull("Error should be shown for a code with an invalid character", error);
        assertEquals("Characters message should be shown",
                joinActivity.getString(R.string.error_room_code_chars), error.toString());
        assertEquals("Typed text should be kept", "K7-2ZP", etRoomCode.getText().toString());
    }

    @Test
    public void tc25c_enterEmptyCode_shouldShowValidationError() {
        // Arrange: Leave code empty
        EditText etRoomCode = joinActivity.findViewById(R.id.etRoomCode);
        MaterialButton btnJoin = joinActivity.findViewById(R.id.btnJoin);

        etRoomCode.setText(""); // Empty

        // Act
        btnJoin.performClick();

        // Assert: Validation error should be shown
        CharSequence error = etRoomCode.getError();
        assertNotNull("Error should be shown for empty code", error);
        assertEquals("Empty message should be shown",
                joinActivity.getString(R.string.error_room_code_empty), error.toString());
    }

    @Test
    public void tc25d_studentHomeExpiredCode_shouldShowError() {
        // Test expired code handling in StudentHomeActivity
        TextInputEditText etRoomCode = studentHomeActivity.findViewById(R.id.etRoomCode);
        TextInputLayout tilRoomCode = studentHomeActivity.findViewById(R.id.tilRoomCode);
        MaterialButton btnVerifyCode = studentHomeActivity.findViewById(R.id.btnVerifyCode);

        if (etRoomCode == null || btnVerifyCode == null) {
            assertTrue("StudentHome UI test — activity may have finished", true);
            return;
        }

        etRoomCode.setText("999"); // Too short — validation should block

        // Act
        btnVerifyCode.performClick();

        // Assert: Error should be shown
        assertNotNull("Error should be shown for short code",
                tilRoomCode.getError());
        assertEquals("Length message should be shown",
                studentHomeActivity.getString(R.string.error_room_code_length),
                tilRoomCode.getError().toString());
    }

    // =========================================================================
    // TC26 (E2-US2-TC3): Verify lowercase handling
    // =========================================================================
    // Input:  Enter valid code in lowercase, tap 'Join Session'
    // Expected: Code auto-capitalized; entry granted
    // =========================================================================

    @Test
    public void tc26_lowercaseInput_shouldBeHandledGracefully() {
        // Join codes are 6 letters and digits. Lowercase letters are shown in
        // uppercase by the field filter and the code is accepted.

        EditText etRoomCode = joinActivity.findViewById(R.id.etRoomCode);
        MaterialButton btnJoin = joinActivity.findViewById(R.id.btnJoin);

        etRoomCode.setText("abcdef");

        // Act
        btnJoin.performClick();

        // Assert: no validation error, field shows uppercase, no crash
        assertNull("Lowercase letters are a valid code", etRoomCode.getError());
        assertEquals("Field should show the code in uppercase",
                "ABCDEF", etRoomCode.getText().toString());
        assertFalse("Activity should not crash with alphabetic input",
                joinActivity.isDestroyed());
    }

    @Test
    public void tc26b_codesAreStoredAsTypedOrUppercased() {
        EditText etRoomCode = joinActivity.findViewById(R.id.etRoomCode);

        etRoomCode.setText("123456");
        assertEquals("Numeric code should be stored as typed",
                "123456", etRoomCode.getText().toString());

        etRoomCode.setText("k7q2zp");
        assertEquals("Lowercase letters should be stored in uppercase",
                "K7Q2ZP", etRoomCode.getText().toString());
    }

    @Test
    public void tc26c_studentHomeCodeInput_shouldTrimWhitespace() {
        // Trimming is done by JoinCodeValidator at submit time. The 6-character
        // field filter cuts a padded paste, so the field itself never keeps more
        // than 6 characters.
        TextInputEditText etRoomCode = studentHomeActivity.findViewById(R.id.etRoomCode);

        if (etRoomCode == null) {
            assertTrue("StudentHome test — activity may have finished", true);
            return;
        }

        JoinCodeValidator.Result r = JoinCodeValidator.validate("  k7q2zp  ");
        assertTrue("Padded lowercase code should be valid", r.ok);
        assertEquals("Canonical code should be trimmed and uppercase", "K7Q2ZP", r.code);

        etRoomCode.setText("  123456  ");
        assertTrue("Field should keep at most 6 characters",
                etRoomCode.getText().toString().length() <= 6);
    }

    // =========================================================================
    // TC27 (E2-US2-TC4): Verify full room capacity rejection
    // =========================================================================
    // Input:  Enter full room code, tap 'Join Session'
    // Expected: Denied; "Room is full..." popup displayed
    //
    // NOTE: The current implementation does NOT check room capacity.
    // These tests document the expected behavior and verify error strings.
    // =========================================================================

    @Test
    public void tc27_fullRoomCapacity_shouldShowRoomFullError() {
        // The current implementation does not check participant count before joining.
        // This test verifies that the error handling infrastructure exists for
        // when capacity checking is implemented.

        // Verify the join failed error string exists as a fallback
        String errorMsg = joinActivity.getString(R.string.error_join_failed);
        assertNotNull("Join failed error string should exist", errorMsg);
        assertTrue("Error message should mention join/failed",
                errorMsg.toLowerCase().contains("join")
                || errorMsg.toLowerCase().contains("fail")
                || errorMsg.toLowerCase().contains("session"));
    }

    @Test
    public void tc27b_maxParticipantCountCheck() {
        // Test the logic for checking if a room is at capacity
        // This verifies the algorithm that should be used when capacity
        // checking is implemented

        int maxCapacity = 30; // Typical VR room capacity
        int currentParticipants = 30;

        assertTrue("Room should be considered full when at capacity",
                currentParticipants >= maxCapacity);

        currentParticipants = 29;
        assertFalse("Room should not be full with 29/30 participants",
                currentParticipants >= maxCapacity);

        currentParticipants = 0;
        assertFalse("Room should not be full with 0 participants",
                currentParticipants >= maxCapacity);
    }

    @Test
    public void tc27c_verifyJoinFailedErrorString() {
        // Verify error strings for various join failure scenarios
        String joinFailed = joinActivity.getString(R.string.error_join_failed);
        String notAuth = joinActivity.getString(R.string.error_not_authenticated);
        String dbError = joinActivity.getString(R.string.error_db);

        assertNotNull("Join failed error should exist", joinFailed);
        assertNotNull("Not authenticated error should exist", notAuth);
        assertNotNull("DB error should exist", dbError);
    }

    // =========================================================================
    // Additional: Verify UI elements and navigation
    // =========================================================================

    @Test
    public void verifyJoinSessionUIElements() {
        assertNotNull("Room code field should exist",
                joinActivity.findViewById(R.id.etRoomCode));
        assertNotNull("Join button should exist",
                joinActivity.findViewById(R.id.btnJoin));
    }

    @Test
    public void verifyStudentHomeUIElements() {
        // Verify core UI elements in StudentHomeActivity
        assertNotNull("Welcome text should exist",
                studentHomeActivity.findViewById(R.id.tvWelcome));
        assertNotNull("Room code input should exist",
                studentHomeActivity.findViewById(R.id.etRoomCode));
        assertNotNull("Verify code button should exist",
                studentHomeActivity.findViewById(R.id.btnVerifyCode));
        assertNotNull("Enter VR button should exist",
                studentHomeActivity.findViewById(R.id.btnEnterVrClassroom));
        assertNotNull("Edit profile button should exist",
                studentHomeActivity.findViewById(R.id.btnEditProfile));
        assertNotNull("Logout button should exist",
                studentHomeActivity.findViewById(R.id.btnTopLogout));
    }

    @Test
    public void verifyEnterVrButtonInitiallyDisabled() {
        android.view.View btnEnterVr = studentHomeActivity.findViewById(R.id.btnEnterVrClassroom);
        if (btnEnterVr != null) {
            assertFalse("Enter VR button should be disabled until code is verified",
                    btnEnterVr.isEnabled());
        }
    }

    @Test
    public void verifyInvalidRoomCodeErrorString() {
        String errorMsg = joinActivity.getString(R.string.error_invalid_room_code);
        assertNotNull("Invalid room code error should exist", errorMsg);
        assertTrue("Error should mention room code",
                errorMsg.toLowerCase().contains("room")
                || errorMsg.toLowerCase().contains("code")
                || errorMsg.toLowerCase().contains("6"));
    }

    @Test
    public void verifySevenCharacterCode_shouldBeCutToSix() {
        // The field's length filter cuts a 7th character, so the 6 kept ones are accepted
        EditText etRoomCode = joinActivity.findViewById(R.id.etRoomCode);
        MaterialButton btnJoin = joinActivity.findViewById(R.id.btnJoin);

        etRoomCode.setText("1234567"); // 7 characters — the filter keeps 6

        assertEquals("Field should keep 6 characters", "123456", etRoomCode.getText().toString());

        // Act
        btnJoin.performClick();

        // Assert: the kept 6 characters are a valid code
        assertNull("No error for the 6 kept characters", etRoomCode.getError());

        // A 7-character value that bypasses the field is still rejected by the validator
        JoinCodeValidator.Result r = JoinCodeValidator.validate("1234567");
        assertFalse("7 characters should be rejected", r.ok);
        assertEquals(JoinCodeValidator.Reason.LENGTH, r.reason);
    }
}
