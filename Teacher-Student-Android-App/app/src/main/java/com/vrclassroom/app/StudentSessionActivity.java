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
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.InputDevice;
import android.view.MotionEvent;

import androidx.webkit.WebViewAssetLoader;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import android.Manifest;
import android.content.pm.PackageManager;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.ChildEventListener;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.Query;
import com.google.firebase.database.ServerValue;
import com.google.firebase.database.ValueEventListener;
import org.json.JSONObject;
import android.os.Handler;
import android.os.Looper;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class StudentSessionActivity extends AppCompatActivity {

    private WebView webView;
    private String roomCode;
    private FirebaseAuth mAuth;
    private DatabaseReference mDatabase;
    private boolean isMuted = false;
    private boolean isHandRaised = false;
    private volatile boolean isFocusActive = false;
    private volatile boolean isVrActive = false;
    private boolean rTriggerDown = false;
    private boolean lTriggerDown = false;
    private AlertDialog leaveConfirmDialog;

    // Teacher mute lock (Requirement 4). The last known value is kept when a read fails (4.12).
    // teacherMuteKnown is false until the first participant snapshot arrives; the page refuses
    // to unmute while the lock is unknown, and so does the bridge.
    private volatile boolean teacherMuteLocked = false;
    private volatile boolean teacherMuteKnown = false;
    private volatile boolean lastRaisedHand = false;
    private Boolean lastSessionMuted = null;
    private static final long LISTENER_RETRY_MS = 3000;

    private com.google.firebase.database.ValueEventListener sessionListener;
    private com.google.firebase.database.ValueEventListener participantListener;
    private String liveClassId;
    private String liveStudentName = "Student";
    private Query liveChatQuery;
    private ChildEventListener liveChatListener;
    private final Set<String> liveChatSeenIds = new HashSet<>();
    private volatile boolean liveChatInitialLoaded = false;
    private final Handler listenerRetryHandler = new Handler(Looper.getMainLooper());
    private final Runnable participantRetryRunnable = new Runnable() {
        @Override
        public void run() {
            attachParticipantListener();
        }
    };

    private final Handler heartbeatHandler = new Handler(Looper.getMainLooper());
    private final Runnable heartbeatRunnable = new Runnable() {
        @Override
        public void run() {
            FirebaseUser user = mAuth.getCurrentUser();
            if (user != null && roomCode != null) {
                Map<String, Object> hb = new HashMap<>();
                hb.put("lastSeen", ServerValue.TIMESTAMP);
                hb.put("lastSeenAt", System.currentTimeMillis());
                mDatabase.child("sessions").child(roomCode).child("participants")
                        .child(user.getUid()).updateChildren(hb);
                mDatabase.child("attendance").child(roomCode)
                        .child(user.getUid()).updateChildren(hb);
            }
            heartbeatHandler.postDelayed(this, 15000);
        }
    };

    private void attachPresence() {
        FirebaseUser user = mAuth.getCurrentUser();
        if (user != null && roomCode != null) {
            DatabaseReference participantRef = mDatabase.child("sessions").child(roomCode).child("participants").child(user.getUid());
            DatabaseReference attendanceRef = mDatabase.child("attendance").child(roomCode).child(user.getUid());

            Map<String, Object> joinUpdates = new HashMap<>();
            joinUpdates.put("status", "active");
            joinUpdates.put("leftAt", null);
            joinUpdates.put("lastSeen", ServerValue.TIMESTAMP);
            joinUpdates.put("lastSeenAt", System.currentTimeMillis());
            participantRef.updateChildren(joinUpdates);
            attendanceRef.updateChildren(joinUpdates);

            Map<String, Object> disconnectUpdates = new HashMap<>();
            disconnectUpdates.put("status", "left");
            disconnectUpdates.put("leftAt", ServerValue.TIMESTAMP);
            attendanceRef.onDisconnect().updateChildren(disconnectUpdates);
            // 5.8, 6.4: a lost connection also lowers the hand and clears inVR (participant node only)
            Map<String, Object> participantDisconnect = new HashMap<>(disconnectUpdates);
            participantDisconnect.putAll(MuteLock.leaveFields());
            participantRef.onDisconnect().updateChildren(participantDisconnect);

            heartbeatHandler.removeCallbacks(heartbeatRunnable);
            heartbeatHandler.postDelayed(heartbeatRunnable, 15000);
        }
    }

    private void markStudentLeft() {
        heartbeatHandler.removeCallbacks(heartbeatRunnable);
        // mAuth is still null when onCreate rejected the room code and called finish().
        if (mAuth == null) return;
        FirebaseUser user = mAuth.getCurrentUser();
        if (user != null && roomCode != null) {
            Map<String, Object> leaveUpdate = new HashMap<>();
            leaveUpdate.put("status", "left");
            leaveUpdate.put("leftAt", ServerValue.TIMESTAMP);
            // 5.8, 6.3: leaving lowers the hand and clears inVR (participant node only)
            Map<String, Object> participantLeave = new HashMap<>(leaveUpdate);
            participantLeave.putAll(MuteLock.leaveFields());
            mDatabase.child("sessions").child(roomCode).child("participants")
                    .child(user.getUid()).updateChildren(participantLeave);
            mDatabase.child("attendance").child(roomCode)
                    .child(user.getUid()).updateChildren(leaveUpdate);
            isHandRaised = false;
            lastRaisedHand = false;
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // 9.7, 9.9 to 9.11: the intent extra is validated again here, before any database or JavaScript
        // call. Only the canonical code (A-Z0-9) is kept, so it is safe inside the JavaScript string below.
        JoinCodeValidator.Result codeResult =
                JoinCodeValidator.validate(getIntent().getStringExtra("roomCode"));
        if (!codeResult.ok) {
            Toast.makeText(this, getString(JoinCodeValidator.messageResId(codeResult.reason)),
                    Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        roomCode = codeResult.code;

        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        enterImmersiveMode();
        
        mAuth = FirebaseAuth.getInstance();
        mDatabase = FirebaseDatabase.getInstance().getReference();
        
        attachPresence();
        
        // Explicitly check and request OS-level RECORD_AUDIO permission before entering VR activity
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA}, 1234);
        } else {
            setupWebView();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        enterImmersiveMode();
        SessionAudioHelper.enableCommunicationAudio(this);
    }

    @Override
    protected void onDestroy() {
        if (leaveConfirmDialog != null && leaveConfirmDialog.isShowing()) {
            leaveConfirmDialog.dismiss();
        }
        markStudentLeft();
        detachModerationListeners();
        detachLiveChatListener();
        super.onDestroy();
        SessionAudioHelper.restoreNormalAudio(this);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            enterImmersiveMode();
        }
    }

    private void enterImmersiveMode() {
        try {
            android.view.View decorView = getWindow().getDecorView();
            androidx.core.view.WindowInsetsControllerCompat controller =
                    androidx.core.view.WindowCompat.getInsetsController(getWindow(), decorView);
            if (controller != null) {
                controller.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars());
                controller.setSystemBarsBehavior(androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            } else {
                decorView.setSystemUiVisibility(
                        android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | android.view.View.SYSTEM_UI_FLAG_FULLSCREEN
                );
            }
        } catch (Throwable t) {
            android.util.Log.w("VR_STUDENT", "Error entering immersive mode: " + t.getMessage());
        }
    }
    
    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 1234) {
            if (!SessionAudioHelper.hasRecordAudioPermission(this)) {
                Toast.makeText(this,
                        "Microphone permission denied. Joining in listen-only mode.",
                        Toast.LENGTH_LONG).show();
            }
            setupWebView();
        }
    }

    private void setupWebView() {
        if (webView != null && webView.getParent() != null) return; // already setup
        
        // Optimize hardware audio routing for WebRTC communication (API 31+ safe)
        SessionAudioHelper.enableCommunicationAudio(this);

        webView = new WebView(this);
        setContentView(webView);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                runOnUiThread(() -> {
                    String[] allowed = SessionAudioHelper.filterGrantedWebResources(
                            StudentSessionActivity.this, request.getResources());
                    if (allowed.length > 0) {
                        request.grant(allowed);
                    } else {
                        request.deny();
                    }
                });
            }

            @Override
            public void onShowCustomView(android.view.View view, CustomViewCallback callback) {
                super.onShowCustomView(view, callback);
                enterImmersiveMode();
            }

            @Override
            public void onHideCustomView() {
                super.onHideCustomView();
                enterImmersiveMode();
            }

            @Override
            public boolean onConsoleMessage(android.webkit.ConsoleMessage message) {
                android.util.Log.d("VR_STUDENT", message.message() + " -- Line " + message.lineNumber() + " of " + message.sourceId());
                return true;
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
                if (!isSetupComplete && url != null && url.contains("vr_classroom.html")) {
                    isSetupComplete = true;
                    webView.evaluateJavascript("updateRoomCode('" + roomCode + "');", null);
                    // The participant snapshot may have arrived before the page was ready (4.10).
                    pushLockStateToPage();
                    pushHandStateToPage();
                }
            }
        });
        
        webView.addJavascriptInterface(new WebAppInterface(), "AndroidBridge");
        
        // Enable focus for Bluetooth controller key/motion events
        webView.setFocusable(true);
        webView.setFocusableInTouchMode(true);
        webView.requestFocus();
        
        webView.loadUrl("https://appassets.androidplatform.net/assets/vr_classroom.html");
        
        attachModerationListeners();
        attachLiveChatListener();
    }

    private class WebAppInterface {
        @JavascriptInterface
        public void setMuteState(boolean muted) {
            FirebaseUser user = mAuth.getCurrentUser();
            if (user != null && roomCode != null) {
                // 4.5: while the teacher lock is on (or not yet known) the mic cannot be turned on.
                if (!muted && refuseUnmute()) return;
                isMuted = muted;
                mDatabase.child("sessions").child(roomCode).child("participants")
                        .child(user.getUid()).child("isMuted").setValue(muted);
            }
        }

        /** Hand toggle for older pages. New pages call setHandRaised(boolean). */
        @JavascriptInterface
        public void raiseHand() {
            setHandRaised(!isHandRaised);
        }

        /** 5.1, 5.2: one update of raisedHand and raisedHandAt. The lock never blocks this (5.3). */
        @JavascriptInterface
        public void setHandRaised(boolean raised) {
            FirebaseUser user = mAuth.getCurrentUser();
            if (user != null && roomCode != null) {
                isHandRaised = raised;
                lastRaisedHand = raised;
                Map<String, Object> hand = new HashMap<>();
                hand.put("raisedHand", raised);
                hand.put("raisedHandAt", raised ? ServerValue.TIMESTAMP : null);
                mDatabase.child("sessions").child(roomCode).child("participants")
                        .child(user.getUid()).updateChildren(hand);
            }
        }

        /** 6.1, 6.2, 6.4: inVR follows the VR mode; the server clears it if the connection is lost. */
        @JavascriptInterface
        public void setInVR(boolean inVR) {
            FirebaseUser user = mAuth.getCurrentUser();
            if (user != null && roomCode != null) {
                DatabaseReference ref = mDatabase.child("sessions").child(roomCode).child("participants")
                        .child(user.getUid()).child("inVR");
                ref.setValue(inVR);
                if (inVR) {
                    ref.onDisconnect().setValue(false);
                } else {
                    ref.onDisconnect().cancel();
                }
            }
        }

        /** 7.5: the teacher uses this id to mute or kick the right Jitsi participant. */
        @JavascriptInterface
        public void setJitsiId(String jitsiId) {
            FirebaseUser user = mAuth.getCurrentUser();
            if (user != null && roomCode != null && jitsiId != null && !jitsiId.isEmpty()) {
                mDatabase.child("sessions").child(roomCode).child("participants")
                        .child(user.getUid()).child("jitsiId").setValue(jitsiId);
            }
        }

        @JavascriptInterface
        public void toggleMute() {
            FirebaseUser user = mAuth.getCurrentUser();
            if (user != null && roomCode != null) {
                boolean next = !isMuted;
                if (!next && refuseUnmute()) return;
                isMuted = next;
                mDatabase.child("sessions").child(roomCode).child("participants")
                        .child(user.getUid()).child("isMuted").setValue(isMuted);
            }
        }

        @JavascriptInterface
        public void setFocusActive(boolean active) {
            isFocusActive = active;
        }

        @JavascriptInterface
        public void setVrActive(boolean active) {
            isVrActive = active;
        }

        @JavascriptInterface
        public void sendLiveClassChat(String text) {
            if (TextUtils.isEmpty(liveClassId) || mAuth == null) return;
            FirebaseUser user = mAuth.getCurrentUser();
            if (user == null) return;
            String trimmed = text != null ? text.trim() : "";
            if (trimmed.isEmpty() || trimmed.length() > 1000) return;

            Map<String, Object> msgData = new HashMap<>();
            msgData.put("senderId", user.getUid());
            msgData.put("senderName", liveStudentName);
            msgData.put("senderRole", "student");
            msgData.put("text", trimmed);
            msgData.put("timestamp", ServerValue.TIMESTAMP);

            mDatabase.child("classChats").child(liveClassId).push().setValue(msgData)
                    .addOnFailureListener(e -> runOnUiThread(() ->
                            Toast.makeText(StudentSessionActivity.this,
                                    FirebaseErrorParser.getFriendlyErrorMessage(e, StudentSessionActivity.this),
                                    Toast.LENGTH_SHORT).show()));
        }

        @JavascriptInterface
        public void requestEndClass() {
            runOnUiThread(() -> confirmLeaveSession());
        }

        @JavascriptInterface
        public void endClass() {
            markStudentLeft();
            runOnUiThread(() -> finish());
        }
    }

    private void confirmLeaveSession() {
        if (isFinishing() || isDestroyed()) return;
        if (leaveConfirmDialog != null && leaveConfirmDialog.isShowing()) return;
        leaveConfirmDialog = new AlertDialog.Builder(this)
                .setTitle(R.string.leave_class_confirm_title)
                .setMessage(R.string.leave_class_confirm_message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.btn_leave_class_short, (d, which) -> {
                    if (webView != null) {
                        webView.evaluateJavascript("if(window.handleVRExplicitLeave) window.handleVRExplicitLeave();", null);
                    }
                    markStudentLeft();
                    finish();
                })
                .create();
        leaveConfirmDialog.show();
    }

    private void attachModerationListeners() {
        FirebaseUser user = mAuth.getCurrentUser();
        if (user == null || roomCode == null) return;

        // Listen for Global Mute and End Class
        sessionListener = new com.google.firebase.database.ValueEventListener() {
            @Override
            public void onDataChange(com.google.firebase.database.DataSnapshot snapshot) {
                if (!snapshot.exists()) return;

                // D4: this listener fires on every session field change (heartbeats included). The per-student
                // lock is enforced by the participant listener, so here only the change to "muted" shows a notice.
                Boolean globalMute = snapshot.child("isMuted").getValue(Boolean.class);
                boolean muteNow = globalMute != null && globalMute;
                boolean muteBefore = lastSessionMuted != null && lastSessionMuted;
                boolean firstSnapshot = lastSessionMuted == null;
                lastSessionMuted = muteNow;
                if (muteNow && !muteBefore && !firstSnapshot) {
                    runOnUiThread(() -> Toast.makeText(StudentSessionActivity.this, "The teacher has muted the class", Toast.LENGTH_SHORT).show());
                }


                String status = snapshot.child("status").getValue(String.class);
                if ("closed".equalsIgnoreCase(status) || "ended".equalsIgnoreCase(status)) {
                    runOnUiThread(() -> {
                        Toast.makeText(StudentSessionActivity.this, "The session has been ended by the teacher", Toast.LENGTH_LONG).show();
                        finish();
                    });
                }
            }

            @Override
            public void onCancelled(com.google.firebase.database.DatabaseError error) {}
        };
        mDatabase.child("sessions").child(roomCode).addValueEventListener(sessionListener);

        // Listen for kicks, the teacher mute lock and the raised hand of this student
        attachParticipantListener();
    }

    /**
     * Listens to this student's participant node. The teacher mute lock is read from here on every change
     * and forwarded to the page. It is never cleared from this side (D1): only the teacher unmutes (4.6).
     * If the read fails, the last known lock stays in force and the listener is attached again (4.12).
     */
    private void attachParticipantListener() {
        FirebaseUser user = mAuth.getCurrentUser();
        if (user == null || roomCode == null || isFinishing()) return;
        DatabaseReference ref = mDatabase.child("sessions").child(roomCode).child("participants").child(user.getUid());
        if (participantListener != null) ref.removeEventListener(participantListener);

        participantListener = new com.google.firebase.database.ValueEventListener() {
            @Override
            public void onDataChange(com.google.firebase.database.DataSnapshot snapshot) {
                if (!snapshot.exists()) return;

                Boolean kicked = snapshot.child("kicked").getValue(Boolean.class);
                if (kicked != null && kicked) {
                    runOnUiThread(() -> {
                        Toast.makeText(StudentSessionActivity.this, "You have been removed from the session", Toast.LENGTH_LONG).show();
                        finish();
                    });
                }

                // Only the boolean true is a lock (same rule as MuteLock / buildJoinData).
                boolean locked = MuteLock.isTrue(snapshot.child("mutedByTeacher").getValue());
                boolean newlyLocked = teacherMuteKnown && !teacherMuteLocked && locked;
                boolean newlyUnlocked = teacherMuteKnown && teacherMuteLocked && !locked;
                teacherMuteLocked = locked;
                teacherMuteKnown = true;
                if (locked) {
                    isMuted = true;
                } else if (newlyUnlocked) {
                    isMuted = false;
                }
                if (newlyLocked) {
                    runOnUiThread(() -> Toast.makeText(StudentSessionActivity.this, "You were muted by the teacher", Toast.LENGTH_SHORT).show());
                } else if (newlyUnlocked) {
                    runOnUiThread(() -> Toast.makeText(StudentSessionActivity.this, "Teacher unmuted your microphone", Toast.LENGTH_SHORT).show());
                }
                pushLockStateToPage();

                // D8: one source of truth. The page follows a teacher unmute or lower-hand (5.6, 5.7).
                boolean raised = MuteLock.isTrue(snapshot.child("raisedHand").getValue());
                isHandRaised = raised;
                lastRaisedHand = raised;
                pushHandStateToPage();
            }

            @Override
            public void onCancelled(com.google.firebase.database.DatabaseError error) {
                // Keep teacherMuteLocked as it is and try again.
                android.util.Log.w("VR_STUDENT", "Participant listener cancelled: " + (error != null ? error.getMessage() : ""));
                listenerRetryHandler.removeCallbacks(participantRetryRunnable);
                listenerRetryHandler.postDelayed(participantRetryRunnable, LISTENER_RETRY_MS);
            }
        };
        ref.addValueEventListener(participantListener);
    }

    private void detachModerationListeners() {
        listenerRetryHandler.removeCallbacks(participantRetryRunnable);
        FirebaseUser user = mAuth != null ? mAuth.getCurrentUser() : null;
        if (user == null || roomCode == null) return;
        if (sessionListener != null) {
            mDatabase.child("sessions").child(roomCode).removeEventListener(sessionListener);
            sessionListener = null;
        }
        if (participantListener != null) {
            mDatabase.child("sessions").child(roomCode).child("participants").child(user.getUid())
                    .removeEventListener(participantListener);
            participantListener = null;
        }
    }

    /** True when an unmute must be refused: the lock is on, or it is not known yet (same rule as micReducer). */
    private boolean refuseUnmute() {
        if (teacherMuteLocked || !teacherMuteKnown) {
            // Let the page correct itself (4.5).
            pushLockStateToPage();
            return true;
        }
        return false;
    }

    private void pushLockStateToPage() {
        if (!teacherMuteKnown) return;
        final boolean locked = teacherMuteLocked;
        runOnUiThread(() -> {
            if (webView != null) {
                webView.evaluateJavascript("if(window.setTeacherMuteLock) window.setTeacherMuteLock(" + locked + ");", null);
            }
        });
    }

    private void pushHandStateToPage() {
        final boolean raised = lastRaisedHand;
        runOnUiThread(() -> {
            if (webView != null) {
                webView.evaluateJavascript("if(window.setHandState) window.setHandState(" + raised + ");", null);
            }
        });
    }

    @Override
    public void onBackPressed() {
        if (isFocusActive && webView != null) {
            webView.evaluateJavascript("if(window.exitFocusView) window.exitFocusView();", null);
            return;
        }
        if (isVrActive && webView != null) {
            webView.evaluateJavascript("if(window.exitVR) window.exitVR();", null);
            return;
        }
        confirmLeaveSession();
    }

    @Override
    public void finish() {
        markStudentLeft();
        super.finish();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        int action = event.getAction();
        int keyCode = event.getKeyCode();
        boolean isDown = (action == KeyEvent.ACTION_DOWN);
        // Forward all key events to JavaScript onNativeKey(code, isDown)
        if (webView != null) {
            String js = "if(window.onNativeKey) window.onNativeKey(" + keyCode + "," + isDown + ");";
            webView.evaluateJavascript(js, null);
        }
        // Consume VR-relevant keys so they don't leave the activity
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (isFocusActive) {
                if (isDown && webView != null) {
                    webView.evaluateJavascript("if(window.exitFocusView) window.exitFocusView();", null);
                }
                return true;
            }
            if (isVrActive) {
                if (isDown && webView != null) {
                    webView.evaluateJavascript("if(window.exitVR) window.exitVR();", null);
                }
                return true;
            }
        }
        switch (keyCode) {
            case KeyEvent.KEYCODE_ESCAPE:
                if (isFocusActive && isDown && webView != null) {
                    webView.evaluateJavascript("if(window.exitFocusView) window.exitFocusView();", null);
                } else if (isVrActive && isDown && webView != null) {
                    webView.evaluateJavascript("if(window.exitVR) window.exitVR();", null);
                }
                return true;
            case KeyEvent.KEYCODE_BUTTON_A:
            case KeyEvent.KEYCODE_BUTTON_B:
            case KeyEvent.KEYCODE_BUTTON_C:
            case KeyEvent.KEYCODE_BUTTON_X:
            case KeyEvent.KEYCODE_BUTTON_Y:
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
            case KeyEvent.KEYCODE_SPACE:
            case KeyEvent.KEYCODE_BUTTON_START:
            case KeyEvent.KEYCODE_BUTTON_SELECT:
            case KeyEvent.KEYCODE_BUTTON_R1:
            case KeyEvent.KEYCODE_BUTTON_L1:
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
            case KeyEvent.KEYCODE_HEADSETHOOK:
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_BUTTON_R2:
            case KeyEvent.KEYCODE_BUTTON_L2:
            case KeyEvent.KEYCODE_BUTTON_Z:
            case KeyEvent.KEYCODE_BUTTON_THUMBL:
            case KeyEvent.KEYCODE_BUTTON_THUMBR:
            case KeyEvent.KEYCODE_BUTTON_MODE:
            case KeyEvent.KEYCODE_BUTTON_1:
            case KeyEvent.KEYCODE_BUTTON_2:
            case KeyEvent.KEYCODE_BUTTON_3:
            case KeyEvent.KEYCODE_BUTTON_4:
                return true;
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public boolean onGenericMotionEvent(MotionEvent event) {
        int src = event.getSource();
        boolean isController = (src & (InputDevice.SOURCE_JOYSTICK | InputDevice.SOURCE_GAMEPAD | InputDevice.SOURCE_DPAD)) != 0;
        if (webView != null && isController) {
            float x  = event.getAxisValue(MotionEvent.AXIS_X);
            float y  = event.getAxisValue(MotionEvent.AXIS_Y);
            float rx = event.getAxisValue(MotionEvent.AXIS_Z);
            float ry = event.getAxisValue(MotionEvent.AXIS_RZ);
            float hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X);
            float hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y);
            if (x == 0 && hatX != 0) x = hatX;
            if (y == 0 && hatY != 0) y = hatY;
            String js = "if(window.onNativeAxis) window.onNativeAxis(" + x + "," + y + "," + rx + "," + ry + ");";
            webView.evaluateJavascript(js, null);

            float rTrig = Math.max(event.getAxisValue(MotionEvent.AXIS_RTRIGGER), event.getAxisValue(MotionEvent.AXIS_GAS));
            float lTrig = Math.max(event.getAxisValue(MotionEvent.AXIS_LTRIGGER), event.getAxisValue(MotionEvent.AXIS_BRAKE));
            boolean rNow = rTrig > 0.5f;
            boolean lNow = lTrig > 0.5f;
            if (rNow != rTriggerDown) {
                rTriggerDown = rNow;
                webView.evaluateJavascript("if(window.onNativeKey) window.onNativeKey(" + KeyEvent.KEYCODE_BUTTON_R2 + "," + rNow + ");", null);
            }
            if (lNow != lTriggerDown) {
                lTriggerDown = lNow;
                webView.evaluateJavascript("if(window.onNativeKey) window.onNativeKey(" + KeyEvent.KEYCODE_BUTTON_L2 + "," + lNow + ");", null);
            }
            return true;
        }
        return super.onGenericMotionEvent(event);
    }

    private void attachLiveChatListener() {
        if (mAuth == null || mDatabase == null || TextUtils.isEmpty(roomCode)) return;
        FirebaseUser user = mAuth.getCurrentUser();
        if (user == null) return;

        if (!TextUtils.isEmpty(user.getDisplayName())) {
            liveStudentName = user.getDisplayName();
        } else if (!TextUtils.isEmpty(user.getEmail())) {
            liveStudentName = user.getEmail();
        }
        mDatabase.child("users").child(user.getUid()).child("fullName")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@androidx.annotation.NonNull DataSnapshot snapshot) {
                        String n = snapshot.getValue(String.class);
                        if (!TextUtils.isEmpty(n)) liveStudentName = n;
                    }
                    @Override
                    public void onCancelled(@androidx.annotation.NonNull DatabaseError error) {}
                });

        mDatabase.child("sessions").child(roomCode).child("classId")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@androidx.annotation.NonNull DataSnapshot snapshot) {
                        String cid = snapshot.getValue(String.class);
                        if (!TextUtils.isEmpty(cid)) {
                            liveClassId = cid;
                            startListeningToClassChat(cid);
                        }
                    }
                    @Override
                    public void onCancelled(@androidx.annotation.NonNull DatabaseError error) {}
                });
    }

    private void startListeningToClassChat(String classId) {
        detachLiveChatListener();
        liveChatInitialLoaded = false;
        liveChatSeenIds.clear();
        liveChatQuery = mDatabase.child("classChats").child(classId).orderByChild("timestamp").limitToLast(100);

        liveChatQuery.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@androidx.annotation.NonNull DataSnapshot snapshot) {
                liveChatInitialLoaded = true;
            }
            @Override
            public void onCancelled(@androidx.annotation.NonNull DatabaseError error) {
                liveChatInitialLoaded = true;
            }
        });

        liveChatListener = new ChildEventListener() {
            @Override
            public void onChildAdded(@androidx.annotation.NonNull DataSnapshot snapshot, String previousChildName) {
                String id = snapshot.getKey();
                if (id == null || liveChatSeenIds.contains(id)) return;
                liveChatSeenIds.add(id);

                String senderId = snapshot.child("senderId").getValue(String.class);
                String senderName = snapshot.child("senderName").getValue(String.class);
                String senderRole = snapshot.child("senderRole").getValue(String.class);
                String text = snapshot.child("text").getValue(String.class);
                Long ts = snapshot.child("timestamp").getValue(Long.class);
                long timestamp = ts != null ? ts : System.currentTimeMillis();

                try {
                    JSONObject obj = new JSONObject();
                    obj.put("id", id);
                    obj.put("senderId", senderId != null ? senderId : "");
                    obj.put("senderName", senderName != null ? senderName : "User");
                    obj.put("senderRole", senderRole != null ? senderRole : "student");
                    obj.put("text", text != null ? text : "");
                    obj.put("timestamp", timestamp);
                    FirebaseUser current = mAuth != null ? mAuth.getCurrentUser() : null;
                    boolean isMine = current != null && current.getUid().equals(senderId);
                    obj.put("isMine", isMine);

                    final String jsonStr = obj.toString();
                    runOnUiThread(() -> {
                        if (webView != null) {
                            webView.evaluateJavascript("if(window.onLiveChatMessage) window.onLiveChatMessage(" + jsonStr + ");", null);
                        }
                        if (liveChatInitialLoaded && !isMine && !TextUtils.isEmpty(text)) {
                            String displaySender = !TextUtils.isEmpty(senderName) ? senderName : "Classmate";
                            Toast.makeText(StudentSessionActivity.this,
                                    "💬 " + displaySender + ": " + text,
                                    Toast.LENGTH_SHORT).show();
                        }
                    });
                } catch (Exception ignored) {}
            }

            @Override
            public void onChildChanged(@androidx.annotation.NonNull DataSnapshot snapshot, String previousChildName) {}
            @Override
            public void onChildRemoved(@androidx.annotation.NonNull DataSnapshot snapshot) {}
            @Override
            public void onChildMoved(@androidx.annotation.NonNull DataSnapshot snapshot, String previousChildName) {}
            @Override
            public void onCancelled(@androidx.annotation.NonNull DatabaseError error) {}
        };
        liveChatQuery.addChildEventListener(liveChatListener);
    }

    private void detachLiveChatListener() {
        if (liveChatQuery != null && liveChatListener != null) {
            liveChatQuery.removeEventListener(liveChatListener);
        }
        liveChatQuery = null;
        liveChatListener = null;
    }
}
