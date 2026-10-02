package com.vrclassroom.app;

import android.annotation.SuppressLint;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.widget.Toast;

import androidx.webkit.WebViewAssetLoader;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import android.Manifest;
import android.content.pm.PackageManager;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.ValueEventListener;
import org.json.JSONArray;
import org.json.JSONObject;

public class TeacherSessionActivity extends AppCompatActivity {

    private WebView webView;
    private String roomCode;
    private FirebaseAuth mAuth;
    private DatabaseReference mDatabase;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        
        mAuth = FirebaseAuth.getInstance();
        mDatabase = FirebaseDatabase.getInstance().getReference();
        
        roomCode = getIntent().getStringExtra("roomCode");
        
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA}, 1234);
        } else {
            setupWebView();
        }
    }
    
    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 1234) {
            setupWebView();
        }
    }

    private void setupWebView() {
        if (webView != null && webView.getParent() != null) return; // already setup
        
        webView = new WebView(this);
        setContentView(webView);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);

        
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                request.grant(request.getResources());
            }
        });
        
        final WebViewAssetLoader assetLoader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();

        webView.setWebViewClient(new WebViewClient() {
            private boolean isSetupComplete = false;

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return assetLoader.shouldInterceptRequest(request.getUrl());
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                if (!isSetupComplete && url != null && url.contains("teacher_dashboard.html")) {
                    isSetupComplete = true;
                    webView.evaluateJavascript("updateRoomCode('" + roomCode + "');", null);
                
                    // Set up Firebase listener for participants
                    if (roomCode != null) {
                        mDatabase.child("sessions").child(roomCode).child("participants")
                                .addValueEventListener(new ValueEventListener() {
                                    @Override
                                    public void onDataChange(DataSnapshot snapshot) {
                                        try {
                                            JSONArray studentsArray = new JSONArray();
                                            for (DataSnapshot child : snapshot.getChildren()) {
                                                JSONObject student = new JSONObject();
                                                student.put("id", child.getKey());
                                                
                                                // Optional: fetch real name if you have it stored, or default
                                                String name = "Student";
                                                if (child.hasChild("displayName")) {
                                                    name = child.child("displayName").getValue(String.class);
                                                } else if (child.hasChild("name")) {
                                                    name = child.child("name").getValue(String.class);
                                                } else if (child.hasChild("email")) {
                                                    String email = child.child("email").getValue(String.class);
                                                    if (email != null && email.contains("@")) {
                                                        name = email.split("@")[0];
                                                    }
                                                }
                                                student.put("name", name);
                                                
                                                boolean raisedHand = false;
                                                if (child.hasChild("raisedHand")) {
                                                    Boolean val = child.child("raisedHand").getValue(Boolean.class);
                                                    raisedHand = (val != null && val);
                                                }
                                                student.put("isHandRaised", raisedHand);
                                                studentsArray.put(student);
                                            }
                                            
                                            String jsonString = studentsArray.toString().replace("'", "\\'");
                                            runOnUiThread(() -> {
                                                if (webView != null) {
                                                    webView.evaluateJavascript("syncStudents('" + jsonString + "');", null);
                                                }
                                            });
                                            
                                        } catch (Exception e) {
                                            e.printStackTrace();
                                        }
                                    }
    
                                    @Override
                                    public void onCancelled(DatabaseError error) { }
                                });
                    }
                }
            }
        });
        
        webView.addJavascriptInterface(new WebAppInterface(), "AndroidBridge");
        
        webView.loadUrl("https://appassets.androidplatform.net/assets/teacher_dashboard.html");
    }

    private class WebAppInterface {
        @JavascriptInterface
        public void raiseHand() {
            // Teacher doesn't usually raise hand, but supported
        }

        @JavascriptInterface
        public void toggleMute() {
            // Handled locally in Jitsi
        }

        @JavascriptInterface
        public void endClass() {
            if (roomCode != null) {
                mDatabase.child("sessions").child(roomCode).child("status").setValue("closed");
            }
            runOnUiThread(() -> finish());
        }

        @JavascriptInterface
        public void muteAll() {
            if (roomCode != null) {
                mDatabase.child("sessions").child(roomCode).child("isMuted").setValue(true);
            }
        }

        @JavascriptInterface
        public void unmuteAll() {
            if (roomCode != null) {
                mDatabase.child("sessions").child(roomCode).child("isMuted").setValue(false);
            }
        }

        @JavascriptInterface
        public void muteStudent(String studentId) {
            if (roomCode != null && studentId != null) {
                mDatabase.child("sessions").child(roomCode).child("participants").child(studentId).child("isMuted").setValue(true);
                mDatabase.child("sessions").child(roomCode).child("participants").child(studentId).child("mutedByTeacher").setValue(true);
                mDatabase.child("sessions").child(roomCode).child("participants").child(studentId).child("muteNoticeAt").setValue(System.currentTimeMillis());
            }
        }

        @JavascriptInterface
        public void kickStudent(String studentId) {
            if (roomCode != null && studentId != null) {
                mDatabase.child("sessions").child(roomCode).child("participants").child(studentId).child("kicked").setValue(true);
                mDatabase.child("sessions").child(roomCode).child("participants").child(studentId).child("kickedAt").setValue(System.currentTimeMillis());
            }
        }
    }
}
