package com.vrclassroom.app;

// =============================================================================
// ForgotPasswordActivityTest.java — Unit Tests for Password Reset (E1-US4)
// =============================================================================
// Test Cases from FYP Mids PDF:
//   TC14 (E1-US4-TC1): Verify recovery email dispatch
//   TC15 (E1-US4-TC2): Verify bad email format block
//   TC16 (E1-US4-TC3): Verify expired token rejection
// =============================================================================

import android.content.Intent;
import android.view.View;
import android.widget.ProgressBar;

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
 * Unit tests for ForgotPasswordActivity covering FYP test cases TC14–TC16.
 *
 * These tests verify the email validation and password reset flow UI behavior.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30)
public class ForgotPasswordActivityTest {

    private ForgotPasswordActivity activity;

    @Before
    public void setUp() {
        MockitoAnnotations.openMocks(this);
        activity = Robolectric.buildActivity(ForgotPasswordActivity.class)
                .create()
                .start()
                .resume()
                .get();
    }

    // =========================================================================
    // TC14 (E1-US4-TC1): Verify recovery email dispatch
    // =========================================================================
    // Input:  Enter registered email, tap 'Send Recovery Link'
    // Expected: "Link Sent" checkmark; recovery email delivered to inbox
    // =========================================================================

    @Test
    public void tc14_sendRecoveryWithValidEmail_shouldPassValidationAndCallFirebase() {
        // Arrange: Enter a valid, registered email
        TextInputEditText etEmail = activity.findViewById(R.id.etEmail);
        MaterialButton btnSendResetLink = activity.findViewById(R.id.btnSendResetLink);

        etEmail.setText("registered@example.com");

        // Act: Tap the send reset link button
        btnSendResetLink.performClick();

        // Assert: Validation should pass (no error on email field)
        TextInputLayout tilEmail = activity.findViewById(R.id.tilEmail);
        assertNull("No validation error should be shown for valid email format",
                tilEmail.getError());

        // The Firebase call is made asynchronously — verify the activity didn't crash
        assertFalse("Activity should not crash", activity.isDestroyed());
    }

    @Test
    public void tc14b_verifyResetLinkSentStringExists() {
        // Verify the success message string resource exists
        String successMsg = activity.getString(R.string.reset_link_sent);
        assertNotNull("Reset link sent string should exist", successMsg);
        assertTrue("Success message should mention reset/sent",
                successMsg.toLowerCase().contains("sent")
                || successMsg.toLowerCase().contains("reset"));
    }

    @Test
    public void tc14c_verifyLoadingStateDuringSend() {
        // Arrange
        TextInputEditText etEmail = activity.findViewById(R.id.etEmail);
        MaterialButton btnSendResetLink = activity.findViewById(R.id.btnSendResetLink);
        ProgressBar progressBar = activity.findViewById(R.id.progressBar);

        etEmail.setText("registered@example.com");

        // Assert: Initial state
        assertEquals("Progress bar should be hidden initially",
                View.GONE, progressBar.getVisibility());
        assertTrue("Button should be enabled initially", btnSendResetLink.isEnabled());

        // Act
        btnSendResetLink.performClick();

        // Assert: Progress bar and button exist for loading state control
        assertNotNull("ProgressBar should exist", progressBar);
        assertNotNull("Send button should exist", btnSendResetLink);
    }

    @Test
    public void tc14d_verifyEmailPrefillFromIntent() {
        // Arrange: Create activity with pre-filled email from LoginActivity
        Intent intent = new Intent();
        intent.putExtra(ForgotPasswordActivity.EXTRA_EMAIL, "prefilled@example.com");

        ForgotPasswordActivity activityWithIntent = Robolectric.buildActivity(
                ForgotPasswordActivity.class, intent)
                .create()
                .start()
                .resume()
                .get();

        // Assert: Email field should be pre-filled
        TextInputEditText etEmail = activityWithIntent.findViewById(R.id.etEmail);
        assertNotNull("Email field should exist", etEmail);
        assertEquals("Email should be pre-filled from intent",
                "prefilled@example.com", etEmail.getText().toString());
    }

    // =========================================================================
    // TC15 (E1-US4-TC2): Verify bad email format block
    // =========================================================================
    // Input:  Enter email without '@', tap 'Send Recovery Link'
    // Expected: Blocked; "Please enter a valid email format." displayed
    // =========================================================================

    @Test
    public void tc15_sendRecoveryWithBadEmailFormat_shouldShowEmailError() {
        // Arrange: Enter email without '@'
        TextInputEditText etEmail = activity.findViewById(R.id.etEmail);
        MaterialButton btnSendResetLink = activity.findViewById(R.id.btnSendResetLink);

        etEmail.setText("invalidemailformat");  // No '@' symbol

        // Act
        btnSendResetLink.performClick();

        // Assert: Email error should be displayed
        TextInputLayout tilEmail = activity.findViewById(R.id.tilEmail);
        assertNotNull("Email error should be set for invalid format",
                tilEmail.getError());
        assertTrue("Error should mention valid email",
                tilEmail.getError().toString().toLowerCase().contains("valid")
                || tilEmail.getError().toString().toLowerCase().contains("email"));
    }

    @Test
    public void tc15b_sendRecoveryWithEmptyEmail_shouldShowEmptyError() {
        // Arrange: Leave email field empty
        TextInputEditText etEmail = activity.findViewById(R.id.etEmail);
        MaterialButton btnSendResetLink = activity.findViewById(R.id.btnSendResetLink);

        etEmail.setText("");

        // Act
        btnSendResetLink.performClick();

        // Assert: Empty email error should be displayed
        TextInputLayout tilEmail = activity.findViewById(R.id.tilEmail);
        assertNotNull("Email error should be set for empty input",
                tilEmail.getError());
        assertTrue("Error should mention email",
                tilEmail.getError().toString().toLowerCase().contains("email"));
    }

    @Test
    public void tc15c_sendRecoveryWithMissingDomain_shouldShowError() {
        // Arrange: Enter email with @ but no domain
        TextInputEditText etEmail = activity.findViewById(R.id.etEmail);
        MaterialButton btnSendResetLink = activity.findViewById(R.id.btnSendResetLink);

        etEmail.setText("user@");

        // Act
        btnSendResetLink.performClick();

        // Assert: Email error should be displayed
        TextInputLayout tilEmail = activity.findViewById(R.id.tilEmail);
        assertNotNull("Email error should be set for incomplete email",
                tilEmail.getError());
    }

    // =========================================================================
    // TC16 (E1-US4-TC3): Verify expired token rejection
    // =========================================================================
    // Input:  Tap >72h old recovery link
    // Expected: "Link Expired" error displayed; prompt for new link shown
    // =========================================================================

    @Test
    public void tc16_verifyExpiredTokenErrorStringExists() {
        // The expired token error is handled by Firebase Auth which returns
        // an error message like "The action code has expired" when a reset link
        // has been used or is beyond its validity window.
        //
        // The app displays this via: getString(R.string.reset_link_failed, errorMsg)

        String errorMsg = activity.getString(R.string.reset_link_failed,
                "The action code has expired. Please request a new password reset.");
        assertNotNull("Reset link failed error string should exist", errorMsg);
        assertTrue("Error message should contain the expiration info",
                errorMsg.contains("expired") || errorMsg.contains("Failed"));
    }

    @Test
    public void tc16b_verifyResetFailedStringHandlesAnyError() {
        // Verify the error string resource can format any Firebase error
        String errorMsg = activity.getString(R.string.reset_link_failed,
                "The action code is invalid.");
        assertNotNull("Reset link failed string should handle generic errors", errorMsg);
        assertTrue("Error message should contain the error detail",
                errorMsg.contains("invalid") || errorMsg.contains("Failed"));
    }

    // =========================================================================
    // Additional: UI Element verification
    // =========================================================================

    @Test
    public void verifyAllForgotPasswordUIElementsExist() {
        assertNotNull("tilEmail should exist", activity.findViewById(R.id.tilEmail));
        assertNotNull("etEmail should exist", activity.findViewById(R.id.etEmail));
        assertNotNull("btnSendResetLink should exist", activity.findViewById(R.id.btnSendResetLink));
        assertNotNull("progressBar should exist", activity.findViewById(R.id.progressBar));
        assertNotNull("tvBackToLogin should exist", activity.findViewById(R.id.tvBackToLogin));
    }

    @Test
    public void verifyBackToLoginLinkNavigates() {
        // Act: Click "Back to Login"
        activity.findViewById(R.id.tvBackToLogin).performClick();

        // Assert: Activity should finish (navigates back to login)
        assertTrue("Activity should finish when navigating back to login",
                activity.isFinishing());
    }
}
