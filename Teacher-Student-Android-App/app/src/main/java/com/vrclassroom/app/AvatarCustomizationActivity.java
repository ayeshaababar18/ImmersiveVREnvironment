package com.vrclassroom.app;

import android.annotation.SuppressLint;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.webkit.WebViewAssetLoader;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

/**
 * AvatarCustomizationActivity
 *
 * Runs an offline, built-in 3D Avatar Studio right inside the app using Three.js and WebViewAssetLoader.
 * Zero external accounts, zero third-party dependencies or DNS lookups required.
 *
 * Flow:
 *   1. WebView loads https://appassets.androidplatform.net/assets/avatar_studio.html
 *   2. Student customizes body build, skin tone, hair style & color, top, pants, eye color, glasses.
 *   3. When student taps "Done & Save", the studio calls RpmBridge.onAvatarExported(configJson)
 *   4. We save avatarConfig to Firebase under users/{uid}/avatarConfig and avatarUrl
 *   5. Activity finishes and updates ProfileEditActivity instantly!
 */
public class AvatarCustomizationActivity extends AppCompatActivity {

    private WebView webView;
    private FirebaseAuth mAuth;
    private DatabaseReference mDatabase;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        mAuth     = FirebaseAuth.getInstance();
        mDatabase = FirebaseDatabase.getInstance().getReference();

        webView = new WebView(this);
        setContentView(webView);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);

        webView.setWebChromeClient(new WebChromeClient());

        final WebViewAssetLoader assetLoader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return assetLoader.shouldInterceptRequest(request.getUrl());
            }
        });

        // Bridge called by avatar_studio.html when student taps Save
        webView.addJavascriptInterface(new RpmBridge(), "RpmBridge");

        // Load self-contained local 3D avatar studio
        webView.loadUrl("https://appassets.androidplatform.net/assets/avatar_studio.html");
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.stopLoading();
            webView.destroy();
        }
        super.onDestroy();
    }

    // ── JavascriptInterface Bridge ─────────────────────────────────────────
    private class RpmBridge {

        @JavascriptInterface
        public void onAvatarExported(String payload) {
            if (payload == null || payload.trim().isEmpty()) return;

            FirebaseUser user = mAuth.getCurrentUser();
            if (user == null) {
                runOnUiThread(() ->
                    Toast.makeText(AvatarCustomizationActivity.this,
                        "Not signed in — please log in again.", Toast.LENGTH_LONG).show());
                return;
            }

            String configString = payload.startsWith("avatar_config:") 
                    ? payload.substring("avatar_config:".length()) 
                    : payload;

            // Save the avatar configuration to Firebase
            DatabaseReference userRef = mDatabase.child("users").child(user.getUid());
            userRef.child("avatarConfig").setValue(configString);
            userRef.child("avatarUrl").setValue("avatar_config:" + configString)
                   .addOnSuccessListener(aVoid -> runOnUiThread(() -> {
                       Toast.makeText(AvatarCustomizationActivity.this,
                           "Avatar saved successfully! 🎉", Toast.LENGTH_SHORT).show();
                       finish();
                   }))
                   .addOnFailureListener(e -> runOnUiThread(() ->
                       Toast.makeText(AvatarCustomizationActivity.this,
                           "Failed to save avatar: " + e.getMessage(), Toast.LENGTH_LONG).show()));
        }
    }
}
