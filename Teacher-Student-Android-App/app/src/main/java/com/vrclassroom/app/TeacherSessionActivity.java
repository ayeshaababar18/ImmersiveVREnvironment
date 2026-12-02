package com.vrclassroom.app;

import android.annotation.SuppressLint;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import android.webkit.ConsoleMessage;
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
import com.google.firebase.database.ServerValue;
import com.google.firebase.database.ValueEventListener;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class TeacherSessionActivity extends AppCompatActivity {

    /** logcat tag for flow-state lines sent by the page through AndroidBridge.logFlow (7.13). */
    static final String FLOW_LOG_TAG = "TEACHER_FLOW";
    private static final String WEB_LOG_TAG = "TeacherWebView";
    private static final String FLOW_PREFS = "teacher_flow_state";
    private static final String FLOW_KEY_PREFIX = "flow_";
    private static final int MAX_FLOW_JSON = 16 * 1024;

    private WebView webView;
    private String roomCode;
    private FirebaseAuth mAuth;
    private DatabaseReference mDatabase;

    // Heartbeat: while this screen is open the teacher client keeps sessions/{roomCode}/lastActiveAt
    // fresh. Students and other teacher clients treat a session without a recent heartbeat as stale.
    private final Handler heartbeatHandler = new Handler(Looper.getMainLooper());
    private final Runnable heartbeatRunnable = new Runnable() {
        @Override
        public void run() {
            sendHeartbeat();
            heartbeatHandler.postDelayed(this, SessionLiveness.HEARTBEAT_INTERVAL_MS);
        }
    };
    private DatabaseReference statusRef;
    private ValueEventListener statusListener;
    private boolean heartbeatRunning = false;
    private boolean staleToastShown = false;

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
        watchSessionStatus();
    }

    /**
     * Starts the heartbeat while the session is active and stops it as soon as the session is
     * closed (by this screen, the web console, or the stale-session cleanup), so a closed session
     * is never written to again.
     */
    private void watchSessionStatus() {
        if (roomCode == null || roomCode.isEmpty()) return;
        statusRef = mDatabase.child("sessions").child(roomCode);
        statusListener = new ValueEventListener() {
            @Override
            public void onDataChange(DataSnapshot snapshot) {
                String status = snapshot.child("status").getValue(String.class);
                if (SessionLiveness.isActiveStatus(status)) {
                    startSessionHeartbeat();
                    return;
                }
                stopSessionHeartbeat();
                String reason = snapshot.child("endReason").getValue(String.class);
                if (SessionLiveness.END_REASON_STALE.equals(reason) && !staleToastShown) {
                    staleToastShown = true;
                    Toast.makeText(TeacherSessionActivity.this,
                            R.string.session_closed_inactivity, Toast.LENGTH_LONG).show();
                }
            }

            @Override
            public void onCancelled(DatabaseError error) {}
        };
        statusRef.addValueEventListener(statusListener);
    }

    private void startSessionHeartbeat() {
        if (heartbeatRunning) return;
        heartbeatRunning = true;
        heartbeatHandler.removeCallbacks(heartbeatRunnable);
        heartbeatHandler.post(heartbeatRunnable); // beats now, then every HEARTBEAT_INTERVAL_MS
    }

    private void stopSessionHeartbeat() {
        heartbeatRunning = false;
        heartbeatHandler.removeCallbacks(heartbeatRunnable);
    }

    private void sendHeartbeat() {
        if (roomCode == null || roomCode.isEmpty()) return;
        DatabaseReference sessionRef = mDatabase.child("sessions").child(roomCode);
        Map<String, Object> beat = new HashMap<>();
        beat.put(SessionLiveness.FIELD_LAST_ACTIVE, ServerValue.TIMESTAMP);
        beat.put(SessionLiveness.FIELD_TEACHER_DISCONNECTED, null);
        sessionRef.updateChildren(beat);
        // Records an abrupt connection loss for diagnostics only. It does not end the class, so a
        // short network drop cannot end a lesson; the staleness timeout decides that.
        sessionRef.child(SessionLiveness.FIELD_TEACHER_DISCONNECTED).onDisconnect().setValue(ServerValue.TIMESTAMP);
    }

    @Override
    protected void onResume() {
        super.onResume();
        SessionAudioHelper.enableCommunicationAudio(this);
    }

    @Override
    protected void onDestroy() {
        // The heartbeat intentionally keeps running while the screen is only stopped (teacher
        // switches apps or shares the screen); it ends when the screen is destroyed.
        stopSessionHeartbeat();
        if (statusRef != null) {
            // Do not leave a pending write behind that could stamp a later session with the same code.
            statusRef.child(SessionLiveness.FIELD_TEACHER_DISCONNECTED).onDisconnect().cancel();
        }
        if (statusRef != null && statusListener != null) {
            statusRef.removeEventListener(statusListener);
        }
        statusListener = null;
        super.onDestroy();
        SessionAudioHelper.restoreNormalAudio(this);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 1234) {
            if (!SessionAudioHelper.hasRecordAudioPermission(this)) {
                Toast.makeText(this,
                        "Microphone permission denied. Allow microphone in App Settings to speak.",
                        Toast.LENGTH_LONG).show();
            }
            setupWebView();
        }
    }

    private void setupWebView() {
        if (webView != null && webView.getParent() != null) return; // already setup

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

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                runOnUiThread(() -> {
                    String[] allowed = SessionAudioHelper.filterGrantedWebResources(
                            TeacherSessionActivity.this, request.getResources());
                    if (allowed.length > 0) {
                        request.grant(allowed);
                    } else {
                        request.deny();
                    }
                });
            }

            // Page console output reaches logcat so the teacher flow can be traced on a device (7.13).
            @Override
            public boolean onConsoleMessage(ConsoleMessage msg) {
                String line = msg.message() + " (" + msg.sourceId() + ":" + msg.lineNumber() + ")";
                switch (msg.messageLevel()) {
                    case ERROR: Log.e(WEB_LOG_TAG, line); break;
                    case WARNING: Log.w(WEB_LOG_TAG, line); break;
                    default: Log.i(WEB_LOG_TAG, line); break;
                }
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
                                                if (child.hasChild("status") && "left".equalsIgnoreCase(child.child("status").getValue(String.class))) {
                                                    continue;
                                                }
                                                if (child.hasChild("leftAt") && child.child("leftAt").getValue() != null) {
                                                    continue;
                                                }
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

                                                // Teacher_Mute_Lock, raise-hand time, VR presence and Jitsi id for the roster.
                                                Boolean lockVal = child.child("mutedByTeacher").getValue() instanceof Boolean
                                                        ? (Boolean) child.child("mutedByTeacher").getValue() : null;
                                                student.put("mutedByTeacher", lockVal != null && lockVal);

                                                Object raisedAt = child.child("raisedHandAt").getValue();
                                                if (raisedAt instanceof Number) {
                                                    student.put("raisedHandAt", ((Number) raisedAt).longValue());
                                                }

                                                Object inVrVal = child.child("inVR").getValue();
                                                student.put("inVR", inVrVal instanceof Boolean && (Boolean) inVrVal);

                                                Object jitsiIdVal = child.child("jitsiId").getValue();
                                                if (jitsiIdVal instanceof String && !((String) jitsiIdVal).isEmpty()) {
                                                    student.put("jitsiId", jitsiIdVal);
                                                }
                                                
                                                boolean kicked = false;
                                                if (child.hasChild("kicked")) {
                                                    Boolean val = child.child("kicked").getValue(Boolean.class);
                                                    kicked = (val != null && val);
                                                }
                                                student.put("kicked", kicked);

                                                Object rejoinStatusVal = child.child("rejoinStatus").getValue();
                                                if (rejoinStatusVal instanceof String) {
                                                    student.put("rejoinStatus", rejoinStatusVal);
                                                }
                                                Object rejoinReqAtVal = child.child("rejoinRequestedAt").getValue();
                                                if (rejoinReqAtVal instanceof Number) {
                                                    student.put("rejoinRequestedAt", ((Number) rejoinReqAtVal).longValue());
                                                }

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

        /** Stores the page's flow state JSON for this room code (7.11). */
        @JavascriptInterface
        public void saveFlowState(String json) {
            if (roomCode == null || roomCode.isEmpty() || json == null || json.length() > MAX_FLOW_JSON) return;
            getSharedPreferences(FLOW_PREFS, Context.MODE_PRIVATE)
                    .edit().putString(FLOW_KEY_PREFIX + roomCode, json).apply();
        }

        /** Returns the stored flow state JSON for this room code, or "" when there is none. */
        @JavascriptInterface
        public String getFlowState() {
            if (roomCode == null || roomCode.isEmpty()) return "";
            SharedPreferences prefs = getSharedPreferences(FLOW_PREFS, Context.MODE_PRIVATE);
            return prefs.getString(FLOW_KEY_PREFIX + roomCode, "");
        }

        /** Writes one flow transition line to logcat under the TEACHER_FLOW tag (7.13). */
        @JavascriptInterface
        public void logFlow(String json) {
            if (json == null) return;
            String line = json.length() > MAX_FLOW_JSON ? json.substring(0, MAX_FLOW_JSON) : json;
            Log.i(FLOW_LOG_TAG, line);
        }

        @JavascriptInterface
        public void endClass() {
            if (roomCode != null) {
                // The ended class must not restore its flow state if the room code is reused.
                getSharedPreferences(FLOW_PREFS, Context.MODE_PRIVATE)
                        .edit().remove(FLOW_KEY_PREFIX + roomCode).apply();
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
            muteAllInternal(true);
        }

        @JavascriptInterface
        public void unmuteAll() {
            muteAllInternal(false);
        }

        @JavascriptInterface
        public void muteStudent(String studentId) {
            writeStudentMute(studentId, true);
        }

        @JavascriptInterface
        public void unmuteStudent(String studentId) {
            writeStudentMute(studentId, false);
        }

        @JavascriptInterface
        public void lowerHand(String studentId) {
            if (roomCode != null && isValidUid(studentId)) {
                mDatabase.updateChildren(MuteWrites.buildLowerHandUpdates(roomCode, studentId));
            }
        }

        /** One atomic update for one student (Requirements 4.1, 4.7, 5.6). */
        private void writeStudentMute(String studentId, boolean muted) {
            if (roomCode == null || !isValidUid(studentId)) return;
            mDatabase.updateChildren(MuteWrites.buildMuteUpdates(
                    roomCode, Collections.singletonList(studentId), muted, System.currentTimeMillis()));
        }

        /**
         * Mute all or unmute all (Requirements 4.2, 4.8, 5.6). Reads participants once, picks the
         * uids with MuteWrites.muteAllTargets, and writes everything, including the Session_Mute_Flag,
         * in one update. If the read fails, the Session_Mute_Flag is still written.
         */
        private void muteAllInternal(boolean muted) {
            if (roomCode == null) return;
            final String room = roomCode;
            mDatabase.child("sessions").child(room).child("participants").get()
                    .addOnSuccessListener(snap -> {
                        Map<String, Map<String, Object>> participants = new HashMap<>();
                        for (DataSnapshot child : snap.getChildren()) {
                            String key = child.getKey();
                            if (!isValidUid(key)) continue;
                            Map<String, Object> node = new HashMap<>();
                            Object status = child.child("status").getValue();
                            if (status != null) node.put("status", status);
                            participants.put(key, node);
                        }
                        List<String> uids = MuteWrites.muteAllTargets(participants, muted);
                        mDatabase.updateChildren(MuteWrites.buildMuteAllUpdates(
                                room, uids, muted, System.currentTimeMillis()));
                    })
                    .addOnFailureListener(e -> mDatabase.updateChildren(MuteWrites.buildMuteAllUpdates(
                            room, Collections.<String>emptyList(), muted, System.currentTimeMillis())));
        }

        /** The page is the caller, so reject ids that would address another database path. */
        private boolean isValidUid(String uid) {
            if (uid == null || uid.isEmpty()) return false;
            for (int i = 0; i < uid.length(); i++) {
                char c = uid.charAt(i);
                if (c == '/' || c == '.' || c == '$' || c == '#' || c == '[' || c == ']') return false;
            }
            return true;
        }

        @JavascriptInterface
        public void kickStudent(String studentId) {
            if (roomCode != null && isValidUid(studentId)) {
                Map<String, Object> updates = new HashMap<>();
                updates.put("kicked", true);
                updates.put("kickedAt", System.currentTimeMillis());
                updates.put("status", "left");
                updates.put("leftAt", com.google.firebase.database.ServerValue.TIMESTAMP);
                updates.put("rejoinStatus", null);
                updates.put("rejoinRequestedAt", null);
                mDatabase.child("sessions").child(roomCode).child("participants").child(studentId).updateChildren(updates);
            }
        }

        @JavascriptInterface
        public void approveRejoin(String studentId) {
            if (roomCode != null && isValidUid(studentId)) {
                Map<String, Object> updates = new HashMap<>();
                updates.put("kicked", null);
                updates.put("kickedAt", null);
                updates.put("rejoinStatus", "approved");
                updates.put("rejoinRequestedAt", null);
                mDatabase.child("sessions").child(roomCode).child("participants").child(studentId).updateChildren(updates);
            }
        }

        @JavascriptInterface
        public void denyRejoin(String studentId) {
            if (roomCode != null && isValidUid(studentId)) {
                mDatabase.child("sessions").child(roomCode).child("participants").child(studentId)
                        .child("rejoinStatus").setValue("denied");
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
