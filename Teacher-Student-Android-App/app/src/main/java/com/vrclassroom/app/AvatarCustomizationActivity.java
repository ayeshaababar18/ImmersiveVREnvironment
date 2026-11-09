package com.vrclassroom.app;

import android.annotation.SuppressLint;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

/**
 * AvatarCustomizationActivity
 *
 * Opens a full-screen WebView pointed at Ready Player Me's hosted avatar builder.
 * The student customizes their avatar completely inside the RPM web UI — no manual
 * asset creation or backend setup required.
 *
 * Flow:
 *   1. WebView loads https://demo.readyplayer.me/avatar?frameApi&clearCache&bodyType=fullbody
 *   2. Student customizes body, skin, hair, clothes, eyes, accessories inside RPM's browser UI
 *   3. When student taps "Done", RPM fires a postMessage:
 *         { type: "v1.avatar.exported", url: "https://models.readyplayer.me/XXXX.glb" }
 *   4. We intercept this via a JavascriptInterface and save the URL to Firebase
 *   5. Activity finishes — ProfileEditActivity shows the preview thumbnail
 */
public class AvatarCustomizationActivity extends AppCompatActivity {

    private static final String RPM_URL =
            "https://demo.readyplayer.me/avatar?frameApi&clearCache&bodyType=fullbody";

    private WebView webView;
    private FirebaseAuth mAuth;
    private DatabaseReference mDatabase;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        mAuth     = FirebaseAuth.getInstance();
        mDatabase = FirebaseDatabase.getInstance().getReference();

        // Full-screen WebView, no extra layout file needed
        webView = new WebView(this);
        setContentView(webView);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setAllowFileAccess(false);         // Not needed for RPM iframe
        settings.setAllowContentAccess(false);      // Not needed for RPM iframe

        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient());

        // Bridge that RPM's postMessage will call through injected JS
        webView.addJavascriptInterface(new RpmBridge(), "RpmBridge");

        // After the page finishes loading, inject a listener that:
        //   - subscribes to RPM's frameApi postMessage events
        //   - forwards the resulting GLB URL to our JavascriptInterface
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                view.evaluateJavascript(
                    // Listen for RPM's exported avatar postMessage
                    "(function() {" +
                    "  window.addEventListener('message', function(event) {" +
                    "    try {" +
                    "      var data = typeof event.data === 'string'" +
                    "                 ? JSON.parse(event.data)" +
                    "                 : event.data;" +
                    "      if (data && data.type === 'v1.avatar.exported' && data.url) {" +
                    "        RpmBridge.onAvatarExported(data.url);" +
                    "      }" +
                    "      if (data && data.source === 'readyplayerme'" +
                    "          && data.eventName === 'v1.avatar.exported' && data.data && data.data.url) {" +
                    "        RpmBridge.onAvatarExported(data.data.url);" +
                    "      }" +
                    "    } catch(e) { /* ignore malformed messages */ }" +
                    "  });" +
                    "  console.log('[RPM] postMessage listener installed');" +
                    "})();",
                    null
                );
            }
        });

        webView.loadUrl(RPM_URL);
    }

    @Override
    public void onBackPressed() {
        if (webView.canGoBack()) {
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

    // ── JavascriptInterface ────────────────────────────────────────────────
    private class RpmBridge {

        /**
         * Called by injected JS when RPM fires its v1.avatar.exported postMessage.
         * @param glbUrl  The permanent .glb model URL, e.g.
         *                https://models.readyplayer.me/68abc123def456.glb
         */
        @JavascriptInterface
        public void onAvatarExported(String glbUrl) {
            if (glbUrl == null || !glbUrl.startsWith("https://")) return;

            FirebaseUser user = mAuth.getCurrentUser();
            if (user == null) {
                runOnUiThread(() ->
                    Toast.makeText(AvatarCustomizationActivity.this,
                        "Not signed in — please log in again.", Toast.LENGTH_LONG).show());
                return;
            }

            // Save the GLB URL to Firebase under users/{uid}/avatarUrl
            mDatabase.child("users").child(user.getUid())
                     .child("avatarUrl").setValue(glbUrl)
                     .addOnSuccessListener(aVoid -> runOnUiThread(() -> {
                         Toast.makeText(AvatarCustomizationActivity.this,
                             "Avatar saved! \uD83C\uDF89", Toast.LENGTH_SHORT).show();
                         finish(); // return to ProfileEditActivity
                     }))
                     .addOnFailureListener(e -> runOnUiThread(() ->
                         Toast.makeText(AvatarCustomizationActivity.this,
                             "Failed to save avatar: " + e.getMessage(), Toast.LENGTH_LONG).show()));
        }
    }
}

