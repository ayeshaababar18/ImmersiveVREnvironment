package com.vrclassroom.app;

import androidx.annotation.NonNull;

import com.google.firebase.auth.FirebaseAuth;

/** Supplies the signed-in user's short-lived Firebase ID token to the separately installed Unity app. */
public final class UnityTokenProvider {
    private UnityTokenProvider() { }

    public interface Callback {
        void onSuccess(@NonNull String idToken);
        void onFailure(@NonNull Exception error);
    }

    public static void requestToken(@NonNull Callback callback) {
        if (FirebaseAuth.getInstance().getCurrentUser() == null) {
            callback.onFailure(new IllegalStateException("Sign in before entering VR classroom"));
            return;
        }
        FirebaseAuth.getInstance().getCurrentUser().getIdToken(false)
                .addOnSuccessListener(result -> {
                    String value = result == null ? null : result.getToken();
                    if (value == null || value.trim().isEmpty()) {
                        callback.onFailure(new IllegalStateException("Firebase ID token was not returned"));
                        return;
                    }
                    callback.onSuccess(value);
                })
                .addOnFailureListener(callback::onFailure);
    }
}
