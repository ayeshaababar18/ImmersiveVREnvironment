package com.vrclassroom.app;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.FirebaseAuthInvalidUserException;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.auth.FirebaseAuthWeakPasswordException;

/**
 * Utility to parse raw Firebase exceptions into clean, user-friendly error messages
 * without technical codes, brackets, or raw JSON payloads.
 */
public final class FirebaseErrorParser {

    private FirebaseErrorParser() {}

    @NonNull
    public static String getFriendlyErrorMessage(@Nullable Throwable throwable, @NonNull Context context) {
        if (throwable == null) {
            return context.getString(R.string.error_unknown_generic);
        }

        if (throwable instanceof FirebaseNetworkException) {
            return context.getString(R.string.error_offline);
        }

        if (throwable instanceof FirebaseAuthInvalidUserException) {
            return context.getString(R.string.error_user_not_found);
        }

        if (throwable instanceof FirebaseAuthInvalidCredentialsException) {
            return context.getString(R.string.error_login_failed_password);
        }

        if (throwable instanceof FirebaseAuthUserCollisionException) {
            return context.getString(R.string.error_email_already_registered);
        }

        if (throwable instanceof FirebaseAuthWeakPasswordException) {
            return context.getString(R.string.error_password_short);
        }

        String raw = throwable.getMessage();
        if (raw == null || raw.trim().isEmpty()) {
            return context.getString(R.string.error_unknown_generic);
        }

        String upper = raw.toUpperCase();

        if (upper.contains("INVALID_LOGIN_CREDENTIALS") ||
            upper.contains("INVALID_PASSWORD") ||
            upper.contains("WRONG_PASSWORD") ||
            upper.contains("INVALID_CREDENTIAL")) {
            return context.getString(R.string.error_login_failed_password);
        }

        if (upper.contains("USER_NOT_FOUND") || upper.contains("NO USER RECORD")) {
            return context.getString(R.string.error_user_not_found);
        }

        if (upper.contains("EMAIL_EXISTS") || upper.contains("ALREADY_IN_USE") || upper.contains("ALREADY IN USE")) {
            return context.getString(R.string.error_email_already_registered);
        }

        if (upper.contains("WEAK_PASSWORD")) {
            return context.getString(R.string.error_password_short);
        }

        if (upper.contains("TOO_MANY_REQUESTS") || upper.contains("TOO_MANY_ATTEMPTS") || upper.contains("TRY_LATER")) {
            return context.getString(R.string.error_too_many_attempts);
        }

        if (upper.contains("NETWORK") || upper.contains("OFFLINE") || upper.contains("TIMEOUT")) {
            return context.getString(R.string.error_offline);
        }

        // Clean out raw brackets or JSON artifacts if present
        String clean = raw.replaceAll("\\[.*?\\]", "").replace("Firebase:", "").trim();
        if (clean.isEmpty() || clean.startsWith("{") || clean.startsWith("\"")) {
            return context.getString(R.string.error_login_failed_password);
        }

        return clean;
    }
}

