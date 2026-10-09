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
import java.util.HashMap;
import java.util.Map;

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
        
        android.media.AudioManager audioManager = (android.media.AudioManager) getSystemService(android.content.Context.AUDIO_SERVICE);
        if (audioManager != null) {
            audioManager.setMode(android.media.AudioManager.MODE_IN_COMMUNICATION);
            audioManager.setSpeakerphoneOn(true);
        }

        webView = new WebView(this);
        setContentView(webView);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setMediaPlaybackRequiresUserGesture(false);

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                runOnUiThread(() -> request.grant(request.getResources()));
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
                
                    // Fetch Class Info
                    if (roomCode != null) {
                        mDatabase.child("sessions").child(roomCode).child("classId").addListenerForSingleValueEvent(new ValueEventListener() {
                            @Override
                            public void onDataChange(DataSnapshot snapshot) {
                                String classId = snapshot.getValue(String.class);
                                if (classId != null) {
                                    mDatabase.child("classes").child(classId).addListenerForSingleValueEvent(new ValueEventListener() {
                                        @Override
                                        public void onDataChange(DataSnapshot classSnap) {
                                            String className = "Virtual Classroom";
                                            String subject = "General";
                                            String teacherName = "Teacher";
                                            if (classSnap.hasChild("className")) className = classSnap.child("className").getValue(String.class);
                                            if (classSnap.hasChild("subject")) subject = classSnap.child("subject").getValue(String.class);
                                            if (classSnap.hasChild("teacherName")) teacherName = classSnap.child("teacherName").getValue(String.class);
                                            
                                            final String js = "updateClassInfo('" + className.replace("'", "\\'") + "', '" + subject.replace("'", "\\'") + "', '" + teacherName.replace("'", "\\'") + "');";
                                            runOnUiThread(() -> {
                                                if (webView != null) webView.evaluateJavascript(js, null);
                                            });
                                        }
                                        @Override
                                        public void onCancelled(DatabaseError error) {}
                                    });
                                }
                            }
                            @Override
                            public void onCancelled(DatabaseError error) {}
                        });
                    }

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
                                                
                                                boolean isMuted = false;
                                                if (child.hasChild("isMuted")) {
                                                    Boolean val = child.child("isMuted").getValue(Boolean.class);
                                                    isMuted = (val != null && val);
                                                }
                                                student.put("isMuted", isMuted);
                                                
                                                boolean kicked = false;
                                                if (child.hasChild("kicked")) {
                                                    Boolean val = child.child("kicked").getValue(Boolean.class);
                                                    kicked = (val != null && val);
                                                }
                                                student.put("kicked", kicked);
                                                
                                                studentsArray.put(student);
                                            }
                                            
                                            String jsonString = studentsArray.toString();
                                            String base64Json = android.util.Base64.encodeToString(jsonString.getBytes(java.nio.charset.StandardCharsets.UTF_8), android.util.Base64.NO_WRAP);
                                            runOnUiThread(() -> {
                                                if (webView != null) {
                                                    webView.evaluateJavascript("syncStudents(decodeURIComponent(escape(window.atob('" + base64Json + "'))));", null);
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
                mDatabase.child("sessions").child(roomCode).child("classId").get().addOnSuccessListener(snap -> {
                    String cid = snap.getValue(String.class);
                    Map<String, Object> updates = new HashMap<>();
                    updates.put("sessions/" + roomCode + "/status", "closed");
                    updates.put("sessions/" + roomCode + "/closedAt", System.currentTimeMillis());
                    if (cid != null) {
                        updates.put("classes/" + cid + "/status", "idle");
                        updates.put("classes/" + cid + "/activeSessionCode", null);
                    }
                    mDatabase.updateChildren(updates);
                }).addOnFailureListener(e -> {
                    mDatabase.child("sessions").child(roomCode).child("status").setValue("closed");
                });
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
        public void unmuteStudent(String studentId) {
            if (roomCode != null && studentId != null) {
                mDatabase.child("sessions").child(roomCode).child("participants").child(studentId).child("isMuted").setValue(false);
                mDatabase.child("sessions").child(roomCode).child("participants").child(studentId).child("unmutedByTeacher").setValue(true);
            }
        }

        @JavascriptInterface
        public void kickStudent(String studentId) {
            if (roomCode != null && studentId != null) {
                mDatabase.child("sessions").child(roomCode).child("participants").child(studentId).child("kicked").setValue(true);
                mDatabase.child("sessions").child(roomCode).child("participants").child(studentId).child("kickedAt").setValue(System.currentTimeMillis());
            }
        }

        @JavascriptInterface
        public void openWhiteboard() {
            if (roomCode != null) {
                android.content.Intent intent = new android.content.Intent(TeacherSessionActivity.this, MobileWhiteboardActivity.class);
                intent.putExtra("roomCode", roomCode);
                startActivity(intent);
            }
        }

        @JavascriptInterface
        public void shareRoomCode() {
            if (roomCode != null) {
                String shareBody = getString(R.string.share_code_text, roomCode);
                android.content.Intent sharingIntent = new android.content.Intent(android.content.Intent.ACTION_SEND);
                sharingIntent.setType("text/plain");
                sharingIntent.putExtra(android.content.Intent.EXTRA_TEXT, shareBody);
                startActivity(android.content.Intent.createChooser(sharingIntent, "Share Room Code"));
            }
        }

        @JavascriptInterface
        public void viewAttendance() {
            if (roomCode != null) {
                String today = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(new java.util.Date());
                android.content.Intent intent = new android.content.Intent(TeacherSessionActivity.this, AttendanceReportActivity.class);
                intent.putExtra("roomCode", roomCode);
                intent.putExtra("sessionDate", today);
                startActivity(intent);
            }
        }
    }
}
