package com.vrclassroom.app;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class AgoraTokenProvider {
    // Replace this with the public HTTPS URL of the deployed AgoraTokenServer.
    public static final String TOKEN_SERVER_URL =
            "https://YOUR-TOKEN-SERVER-DOMAIN/issueAgoraToken";

    public interface Callback {
        void onSuccess(@NonNull String token);
        void onFailure(@NonNull Exception error);
    }

    private static final ExecutorService NETWORK = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private AgoraTokenProvider() { }

    public static void fetch(@NonNull String roomCode, @NonNull Callback callback) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            callback.onFailure(new IllegalStateException("Firebase sign-in required"));
            return;
        }

        user.getIdToken(false).addOnSuccessListener(result -> {
            String firebaseIdToken = result.getToken();
            if (firebaseIdToken == null || firebaseIdToken.trim().isEmpty()) {
                callback.onFailure(new IllegalStateException("Firebase ID token was missing"));
                return;
            }

            NETWORK.execute(() -> {
                try {
                    HttpURLConnection connection =
                            (HttpURLConnection) new URL(TOKEN_SERVER_URL).openConnection();
                    connection.setRequestMethod("POST");
                    connection.setConnectTimeout(10000);
                    connection.setReadTimeout(15000);
                    connection.setDoOutput(true);
                    connection.setRequestProperty("Content-Type", "application/json");
                    connection.setRequestProperty("Authorization", "Bearer " + firebaseIdToken);

                    byte[] body = new JSONObject().put("roomCode", roomCode)
                            .toString().getBytes(StandardCharsets.UTF_8);
                    try (OutputStream output = connection.getOutputStream()) {
                        output.write(body);
                    }

                    int status = connection.getResponseCode();
                    InputStream stream = status >= 400
                            ? connection.getErrorStream() : connection.getInputStream();
                    String response = readAll(stream);
                    JSONObject json = new JSONObject(response);
                    if (status < 200 || status >= 300) {
                        throw new IllegalStateException(json.optString("error", "Token server rejected request"));
                    }

                    String token = json.optString("token", "");
                    if (token.trim().isEmpty()) {
                        throw new IllegalStateException("Token server returned no Agora token");
                    }
                    MAIN.post(() -> callback.onSuccess(token));
                } catch (Exception error) {
                    MAIN.post(() -> callback.onFailure(error));
                }
            });
        }).addOnFailureListener(error -> callback.onFailure(error));
    }

    private static String readAll(InputStream stream) throws Exception {
        if (stream == null) return "";
        StringBuilder result = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream))) {
            String line;
            while ((line = reader.readLine()) != null) result.append(line);
        }
        return result.toString();
    }
}