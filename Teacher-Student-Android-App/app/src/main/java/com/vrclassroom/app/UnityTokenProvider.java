package com.vrclassroom.app;

import androidx.annotation.NonNull;

import com.google.firebase.functions.FirebaseFunctions;

import java.util.Map;

/** Requests a short-lived Firebase custom token for the separately installed Unity app. */
public final class UnityTokenProvider {
    private static final String REGION = "asia-south1";
    private static final String FUNCTION_NAME = "createUnityToken";

    private UnityTokenProvider() { }

    public interface Callback {
        void onSuccess(@NonNull String customToken);
        void onFailure(@NonNull Exception error);
    }

    public static void requestToken(@NonNull Callback callback) {
        FirebaseFunctions.getInstance(REGION)
                .getHttpsCallable(FUNCTION_NAME)
                .call()
                .addOnSuccessListener(result -> {
                    Object payload = result.getData();
                    if (!(payload instanceof Map)) {
                        callback.onFailure(new IllegalStateException("Invalid Unity token response"));
                        return;
                    }
                    Object value = ((Map<?, ?>) payload).get("customToken");
                    if (!(value instanceof String) || ((String) value).trim().isEmpty()) {
                        callback.onFailure(new IllegalStateException("Unity token was not returned"));
                        return;
                    }
                    callback.onSuccess((String) value);
                })
                .addOnFailureListener(callback::onFailure);
    }
}
