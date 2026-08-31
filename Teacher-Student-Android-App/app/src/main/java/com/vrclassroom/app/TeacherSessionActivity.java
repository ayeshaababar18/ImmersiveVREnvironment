package com.vrclassroom.app;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.HashMap;
import java.util.Map;

public class TeacherSessionActivity extends AppCompatActivity {

    private static final int MAX_PARTICIPANTS = 30;
    private static final int REQUEST_MICROPHONE_PERMISSION = 5001;
    private static final String PREFS_NAME = "vr_classroom_teacher_session";
    private static final String PREF_ROOM_CODE = "last_room_code";

    private FirebaseAuth mAuth;
    private DatabaseReference mDatabase;

    private String roomCode;
    private String classId; // Can be null for quick sessions

    private TextView tvRoomCode;
    private TextView tvTeacherSessionDetails;
    private TextView tvSessionDuration;
    private MaterialButton btnShareCode;
    private SwitchMaterial switchMuteAll;
    private MaterialButton btnShareScreen;
    private MaterialButton btnOpenWhiteboard;
    private MaterialButton btnEndSession;
    private MaterialButton btnViewAttendance;
    private TextView tvParticipantsLabel;
    private android.widget.ImageButton btnRefreshParticipants;
    private android.widget.LinearLayout llParticipants;
    private MaterialButton btnTeacherMuteSelf;
    private TextView tvBroadcastStatus;
    private boolean isTeacherMuted = false;
    private boolean isScreenSharing = false;
    private boolean isScreenShareStarting = false;
    private boolean isBroadcastOnline = false;
    private boolean hasBroadcastError = false;
    private boolean pendingScreenShare = false;
    private boolean endingSession = false;
    private String agoraToken;
    private boolean agoraTokenRequestInFlight = false;
    private boolean syncingMuteAllSwitch = false;
    private long sessionStartedAt;
    private final android.os.Handler durationHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable durationTicker = new Runnable() {
        @Override public void run() {
            if (sessionStartedAt > 0 && tvSessionDuration != null) {
                long seconds = Math.max(0L, (System.currentTimeMillis() - sessionStartedAt) / 1000L);
                long hours = seconds / 3600L;
                long minutes = (seconds % 3600L) / 60L;
                long remainder = seconds % 60L;
                tvSessionDuration.setText(getString(R.string.session_duration, hours, minutes, remainder));
                durationHandler.postDelayed(this, 1000L);
            }
        }
    };

    private DatabaseReference sessionRef;
    private ValueEventListener sessionListener;
    private DatabaseReference participantsRef;
    private ValueEventListener participantsListener;

    // Removed slide variables and pdfPickerLauncher

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_teacher_session);

        mAuth = FirebaseAuth.getInstance();
        mDatabase = FirebaseDatabase.getInstance().getReference();

        // Get extras
        roomCode = getIntent().getStringExtra("roomCode");
        classId = getIntent().getStringExtra("classId");

        if (roomCode == null) {
            Toast.makeText(this, "Session code missing", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        // Bind views
        tvRoomCode = findViewById(R.id.tvRoomCode);
        tvTeacherSessionDetails = findViewById(R.id.tvTeacherSessionDetails);
        tvSessionDuration = findViewById(R.id.tvSessionDuration);
        btnShareCode = findViewById(R.id.btnShareCode);
        switchMuteAll = findViewById(R.id.switchMuteAll);
        
        btnShareScreen = findViewById(R.id.btnShareScreen);
        btnOpenWhiteboard = findViewById(R.id.btnOpenWhiteboard);
        btnEndSession = findViewById(R.id.btnEndSession);
        btnViewAttendance = findViewById(R.id.btnViewAttendance);
        tvParticipantsLabel = findViewById(R.id.tvParticipantsLabel);
        btnRefreshParticipants = findViewById(R.id.btnRefreshParticipants);
        llParticipants = findViewById(R.id.llParticipants);
        btnTeacherMuteSelf = findViewById(R.id.btnTeacherMuteSelf);
        tvBroadcastStatus = findViewById(R.id.tvBroadcastStatus);

        tvRoomCode.setText(getString(R.string.room_code_value, roomCode));

        // Listeners
        android.widget.ImageButton btnBackSession = findViewById(R.id.btnBackSession);
        if (btnBackSession != null) btnBackSession.setOnClickListener(v -> finish());
        
        btnShareCode.setOnClickListener(v -> shareRoomCode());
        
        btnShareScreen.setOnClickListener(v -> toggleScreenShare());
        btnOpenWhiteboard.setOnClickListener(v -> {
            Intent intent = new Intent(this, MobileWhiteboardActivity.class);
            intent.putExtra("roomCode", roomCode);
            startActivity(intent);
        });
        btnEndSession.setOnClickListener(v -> confirmEndCurrentSession());
        btnViewAttendance.setOnClickListener(v -> openAttendanceReport());
        btnRefreshParticipants.setOnClickListener(v -> {
            Toast.makeText(this, "Refreshing participants...", Toast.LENGTH_SHORT).show();
            attachParticipantsListener();
        });

        // Teacher self-mute toggle
        btnTeacherMuteSelf.setOnClickListener(v -> {
            isTeacherMuted = !isTeacherMuted;
            sendBroadcastServiceAction(ScreenShareService.ACTION_SET_MIC_MUTED, isTeacherMuted);
            mDatabase.child("sessions").child(roomCode).child("teacherMuted").setValue(isTeacherMuted);
            updateBroadcastUi();
        });

        switchMuteAll.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (syncingMuteAllSwitch) return;
            Map<String, Object> updates = new HashMap<>();
            updates.put("isMuted", isChecked);
            FirebaseUser user = mAuth.getCurrentUser();
            if (isChecked) {
                updates.put("mutedBy", user != null ? user.getUid() : "");
                updates.put("mutedAt", System.currentTimeMillis());
            } else {
                updates.put("mutedBy", null);
                updates.put("mutedAt", null);
            }

            mDatabase.child("sessions").child(roomCode)
                    .updateChildren(updates)
                    .addOnSuccessListener(unused -> updateParticipantMuteState(isChecked))
                    .addOnFailureListener(e -> Toast.makeText(this, R.string.mute_status_failed, Toast.LENGTH_SHORT).show());
        });

        // pdfPickerLauncher removed

        // Watch session status
        attachSessionListener();
        attachParticipantsListener();
        ensureTeacherBroadcastStarted();
    }

    // PDF processing methods removed

    private void attachSessionListener() {
        sessionRef = mDatabase.child("sessions").child(roomCode);
        sessionListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists()) {
                    // Session deleted or does not exist
                    Toast.makeText(TeacherSessionActivity.this, "Session no longer exists", Toast.LENGTH_SHORT).show();
                    cleanLocalPreferences();
                    finish();
                    return;
                }
                String status = snapshot.child("status").getValue(String.class);
                Long startedAt = snapshot.child("startedAt").getValue(Long.class);
                if (startedAt == null) startedAt = snapshot.child("createdAt").getValue(Long.class);
                if (startedAt != null && startedAt > 0 && sessionStartedAt != startedAt) {
                    sessionStartedAt = startedAt;
                    durationHandler.removeCallbacks(durationTicker);
                    durationHandler.post(durationTicker);
                }
                if ("closed".equals(status)) {
                    stopTeacherBroadcast();
                    Toast.makeText(TeacherSessionActivity.this, "Session has been closed", Toast.LENGTH_SHORT).show();
                    cleanLocalPreferences();
                    finish();
                    return;
                }
                Boolean isMuted = snapshot.child("isMuted").getValue(Boolean.class);
                if (isMuted != null && isMuted != switchMuteAll.isChecked()) {
                    syncingMuteAllSwitch = true;
                    switchMuteAll.setChecked(isMuted);
                    syncingMuteAllSwitch = false;
                }

                DataSnapshot broadcast = snapshot.child("broadcast");
                isBroadcastOnline = Boolean.TRUE.equals(broadcast.child("online").getValue(Boolean.class));
                hasBroadcastError = broadcast.child("lastError").exists();
                isTeacherMuted = Boolean.TRUE.equals(broadcast.child("micMuted").getValue(Boolean.class));
                isScreenSharing = Boolean.TRUE.equals(broadcast.child("screenSharing").getValue(Boolean.class));
                isScreenShareStarting = Boolean.TRUE.equals(
                        broadcast.child("screenShareStarting").getValue(Boolean.class));
                updateBroadcastUi();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
            }
        };
        sessionRef.addValueEventListener(sessionListener);
    }

    private void attachParticipantsListener() {
        if (participantsRef != null && participantsListener != null) {
            participantsRef.removeEventListener(participantsListener);
        }
        participantsRef = mDatabase.child("sessions").child(roomCode).child("participants");
        participantsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                llParticipants.removeAllViews();
                if (!snapshot.hasChildren()) {
                    TextView empty = new TextView(TeacherSessionActivity.this);
                    empty.setText(R.string.participant_roster_empty);
                    empty.setTextSize(15f);
                    empty.setPadding(8, 12, 8, 12);
                    empty.setTextColor(getResources().getColor(R.color.text_hint));
                    llParticipants.addView(empty);
                    updateTeacherSessionDetails("active", 0);
                    return;
                }

                long count = 0;
                for (DataSnapshot child : snapshot.getChildren()) {
                    // Skip participants who have left
                    Long leftAt = child.child("leftAt").getValue(Long.class);
                    if (leftAt != null) continue;
                    
                    count++;
                    String name = child.child("displayName").getValue(String.class);
                    Boolean isMuted = child.child("isMuted").getValue(Boolean.class);
                    Boolean raised = child.child("raisedHand").getValue(Boolean.class);
                    String participantId = child.getKey();

                    View participantView = getLayoutInflater().inflate(R.layout.item_participant, llParticipants, false);
                    TextView tvName = participantView.findViewById(R.id.tvParticipantName);
                    TextView tvMuted = participantView.findViewById(R.id.tvParticipantMuted);
                    TextView tvStatus = participantView.findViewById(R.id.tvParticipantStatus);
                    MaterialButton btnMuteParticipant = participantView.findViewById(R.id.btnMuteParticipant);
                    MaterialButton btnKickParticipant = participantView.findViewById(R.id.btnKickParticipant);

                    tvName.setText(name != null ? name : "(unknown)");

                    if (isMuted != null && isMuted) {
                        tvMuted.setVisibility(View.VISIBLE);
                        tvMuted.setText(R.string.participant_muted);
                        btnMuteParticipant.setText(R.string.btn_unmute_student);
                    } else {
                        tvMuted.setVisibility(View.VISIBLE);
                        tvMuted.setText(R.string.participant_unmuted);
                        btnMuteParticipant.setText(R.string.btn_mute_student);
                    }

                    if (raised != null && raised) {
                        tvStatus.setVisibility(View.VISIBLE);
                        tvName.setTextColor(getResources().getColor(android.R.color.holo_red_dark));
                    } else {
                        tvStatus.setVisibility(View.GONE);
                        tvName.setTextColor(getResources().getColor(R.color.on_surface));
                    }

                    btnMuteParticipant.setOnClickListener(v -> setParticipantMuted(participantId, !(isMuted != null && isMuted)));

                    // Kick button
                    final String displayName = name != null ? name : "this student";
                    btnKickParticipant.setOnClickListener(v -> {
                        new AlertDialog.Builder(TeacherSessionActivity.this)
                                .setTitle("Kick Student")
                                .setMessage("Remove " + displayName + " from the class?")
                                .setPositiveButton("Kick", (dialog, which) -> kickParticipant(participantId, displayName))
                                .setNegativeButton("Cancel", null)
                                .show();
                    });

                    llParticipants.addView(participantView);
                }
                if (count == 0) {
                    TextView empty = new TextView(TeacherSessionActivity.this);
                    empty.setText(R.string.participant_roster_empty);
                    empty.setTextSize(15f);
                    empty.setPadding(8, 12, 8, 12);
                    empty.setTextColor(ContextCompat.getColor(TeacherSessionActivity.this, R.color.text_hint));
                    llParticipants.addView(empty);
                }
                updateTeacherSessionDetails("active", count);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
            }
        };
        participantsRef.addValueEventListener(participantsListener);
    }

    private void updateParticipantMuteState(boolean isMuted) {
        mDatabase.child("sessions").child(roomCode).child("participants")
                .get()
                .addOnSuccessListener(snapshot -> {
                    Map<String, Object> updates = new HashMap<>();
                    for (DataSnapshot child : snapshot.getChildren()) {
                        if (child.child("leftAt").exists()) continue;
                        updates.put(child.getKey() + "/isMuted", isMuted);
                        updates.put(child.getKey() + "/mutedByTeacher", isMuted);
                        updates.put(child.getKey() + "/muteNoticeAt", System.currentTimeMillis());
                        updates.put(child.getKey() + "/muteNotice", isMuted ? "muted" : "unmuted");
                    }
                    if (!updates.isEmpty()) {
                        mDatabase.child("sessions").child(roomCode).child("participants").updateChildren(updates);
                    }
                    Toast.makeText(this, R.string.mute_status_updated, Toast.LENGTH_SHORT).show();
                })
                    .addOnFailureListener(e -> Toast.makeText(this, R.string.mute_status_failed, Toast.LENGTH_SHORT).show());
    }

    private void setParticipantMuted(String participantId, boolean muted) {
        if (participantId == null) return;
        Map<String, Object> updates = new HashMap<>();
        updates.put("isMuted", muted);
        updates.put("mutedByTeacher", muted);
        updates.put("studentMuted", false);
        updates.put("muteNotice", muted ? "muted" : "unmuted");
        updates.put("muteNoticeAt", System.currentTimeMillis());
        mDatabase.child("sessions").child(roomCode).child("participants").child(participantId)
                .updateChildren(updates)
                .addOnSuccessListener(unused -> Toast.makeText(this, R.string.participant_mute_updated, Toast.LENGTH_SHORT).show())
                    .addOnFailureListener(e -> Toast.makeText(this, R.string.mute_status_failed, Toast.LENGTH_SHORT).show());
    }

    private void kickParticipant(String participantId, String displayName) {
        if (participantId == null) return;
        Map<String, Object> updates = new HashMap<>();
        updates.put("kicked", true);
        updates.put("kickedAt", System.currentTimeMillis());
        updates.put("leftAt", System.currentTimeMillis());
        mDatabase.child("sessions").child(roomCode).child("participants").child(participantId)
                .updateChildren(updates)
                .addOnSuccessListener(unused -> {
                    Toast.makeText(this, displayName + " has been removed from the class.", Toast.LENGTH_SHORT).show();
                })
                .addOnFailureListener(e -> Toast.makeText(this, "Failed to kick student: " + e.getMessage(), Toast.LENGTH_SHORT).show());
    }

    private void openAttendanceReport() {
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());
        Intent intent = new Intent(this, AttendanceReportActivity.class);
        intent.putExtra("roomCode", roomCode);
        intent.putExtra("sessionDate", today);
        startActivity(intent);
    }

    private void shareRoomCode() {
        String shareBody = getString(R.string.share_code_text, roomCode);
        Intent sharingIntent = new Intent(Intent.ACTION_SEND);
        sharingIntent.setType("text/plain");
        sharingIntent.putExtra(Intent.EXTRA_TEXT, shareBody);
        startActivity(Intent.createChooser(sharingIntent, "Share Room Code"));
    }

    private void ensureTeacherBroadcastStarted() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED) {
            requestAgoraTokenAndStartBroadcast();
            return;
        }
        ActivityCompat.requestPermissions(
                this,
                new String[]{Manifest.permission.RECORD_AUDIO},
                REQUEST_MICROPHONE_PERMISSION);
    }

    private void requestAgoraTokenAndStartBroadcast() {
        if (!android.text.TextUtils.isEmpty(agoraToken)) {
            sendBroadcastServiceAction(ScreenShareService.ACTION_START_BROADCAST, false);
            return;
        }
        if (agoraTokenRequestInFlight) return;
        agoraTokenRequestInFlight = true;
        AgoraTokenProvider.fetch(roomCode, new AgoraTokenProvider.Callback() {
            @Override public void onSuccess(@NonNull String token) {
                agoraTokenRequestInFlight = false;
                agoraToken = token;
                if (pendingScreenShare) {
                    pendingScreenShare = false;
                    sendBroadcastServiceAction(ScreenShareService.ACTION_START_SCREEN_SHARE, false);
                }
                sendBroadcastServiceAction(ScreenShareService.ACTION_START_BROADCAST, false);
            }

            @Override public void onFailure(@NonNull Exception error) {
                agoraTokenRequestInFlight = false;
                hasBroadcastError = true;
                updateBroadcastUi();
                Toast.makeText(TeacherSessionActivity.this,
                        "Secure classroom audio is unavailable. Deploy the Agora token function.",
                        Toast.LENGTH_LONG).show();
            }
        });
    }
    private void toggleScreenShare() {
        if (isScreenShareStarting) return;
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            pendingScreenShare = true;
            ensureTeacherBroadcastStarted();
            return;
        }

        String action = isScreenSharing
                ? ScreenShareService.ACTION_STOP_SCREEN_SHARE
                : ScreenShareService.ACTION_START_SCREEN_SHARE;
        isScreenShareStarting = !isScreenSharing;
        updateBroadcastUi();
        sendBroadcastServiceAction(action, false);
        Toast.makeText(this,
                isScreenSharing ? R.string.screen_share_stopping : R.string.screen_share_starting,
                Toast.LENGTH_SHORT).show();
    }

    private void sendBroadcastServiceAction(String action, boolean muted) {
        Intent serviceIntent = new Intent(this, ScreenShareService.class)
                .setAction(action)
                .putExtra(ScreenShareService.EXTRA_ROOM_CODE, roomCode)
                .putExtra(ScreenShareService.EXTRA_MUTED, muted);
        if (!android.text.TextUtils.isEmpty(agoraToken)) {
            serviceIntent.putExtra(ScreenShareService.EXTRA_AGORA_TOKEN, agoraToken);
        }
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent);
            } else {
                startService(serviceIntent);
            }
        } catch (RuntimeException error) {
            isScreenShareStarting = false;
            hasBroadcastError = true;
            updateBroadcastUi();
            Toast.makeText(this, R.string.teacher_broadcast_start_failed,
                    Toast.LENGTH_LONG).show();
        }
    }

    private void stopTeacherBroadcast() {
        stopService(new Intent(this, ScreenShareService.class));
    }

    private void updateBroadcastUi() {
        if (btnTeacherMuteSelf != null) {
            btnTeacherMuteSelf.setText(isTeacherMuted ? R.string.teacher_mic_off : R.string.teacher_mic_on);
            btnTeacherMuteSelf.setStrokeColor(android.content.res.ColorStateList.valueOf(
                    ContextCompat.getColor(this, isTeacherMuted ? R.color.error : R.color.outline)));
        }
        if (btnShareScreen != null) {
            btnShareScreen.setEnabled(!isScreenShareStarting && isBroadcastOnline);
            btnShareScreen.setText(isScreenShareStarting
                    ? R.string.screen_share_waiting_permission
                    : (isScreenSharing ? R.string.btn_stop_screen_share : R.string.btn_start_screen_share));
        }
        if (tvBroadcastStatus != null) {
            tvBroadcastStatus.setText(hasBroadcastError
                    ? R.string.teacher_broadcast_error
                    : (!isBroadcastOnline
                    ? R.string.teacher_broadcast_connecting
                    : (isScreenSharing
                    ? R.string.teacher_broadcast_screen_live
                    : (isTeacherMuted ? R.string.teacher_broadcast_mic_muted : R.string.teacher_broadcast_mic_live))));
            tvBroadcastStatus.setTextColor(ContextCompat.getColor(
                    this, hasBroadcastError ? R.color.error : (isTeacherMuted ? R.color.text_hint : R.color.primary)));
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQUEST_MICROPHONE_PERMISSION) return;

        if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            requestAgoraTokenAndStartBroadcast();
        } else {
            pendingScreenShare = false;
            Toast.makeText(this, R.string.teacher_microphone_permission_required, Toast.LENGTH_LONG).show();
            if (tvBroadcastStatus != null) tvBroadcastStatus.setText(R.string.teacher_broadcast_permission_needed);
        }
    }

    private void confirmEndCurrentSession() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.end_session_confirm_title)
                .setMessage(R.string.end_session_confirm_message)
                .setPositiveButton(R.string.btn_confirm, (dialog, which) -> endCurrentSession())
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void endCurrentSession() {
        if (endingSession) return;
        endingSession = true;
        if (btnEndSession != null) btnEndSession.setEnabled(false);
        Map<String, Object> updates = new HashMap<>();
        updates.put("sessions/" + roomCode + "/status", "closed");
        updates.put("sessions/" + roomCode + "/closedAt", System.currentTimeMillis());
        if (sessionStartedAt > 0) {
            long durationSeconds = Math.max(0L, (System.currentTimeMillis() - sessionStartedAt) / 1000L);
            updates.put("sessions/" + roomCode + "/durationSeconds", durationSeconds);
        }
        updates.put("sessions/" + roomCode + "/updatedAt", System.currentTimeMillis());

        if (classId != null) {
            updates.put("classes/" + classId + "/activeSessionCode", null);
            updates.put("classes/" + classId + "/status", "idle");
        }

        mDatabase.updateChildren(updates)
                .addOnSuccessListener(unused -> {
                    stopTeacherBroadcast();
                    Toast.makeText(this, R.string.session_ended, Toast.LENGTH_SHORT).show();
                    cleanLocalPreferences();
                    finish();
                })
                .addOnFailureListener(e -> {
                    endingSession = false;
                    if (btnEndSession != null) btnEndSession.setEnabled(true);
                    Toast.makeText(this, "Failed to end session: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
    }

    private void cleanLocalPreferences() {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                .remove(PREF_ROOM_CODE)
                .remove("last_class_id")
                .apply();
    }

    private void updateTeacherSessionDetails(String status, long participantCount) {
        if (tvTeacherSessionDetails == null) return;
        tvTeacherSessionDetails.setText(getString(
                R.string.session_details_teacher,
                roomCode,
                status,
                participantCount,
                MAX_PARTICIPANTS));
    }

    @Override
    protected void onDestroy() {
        durationHandler.removeCallbacks(durationTicker);
        super.onDestroy();
        if (sessionRef != null && sessionListener != null) {
            sessionRef.removeEventListener(sessionListener);
        }
        if (participantsRef != null && participantsListener != null) {
            participantsRef.removeEventListener(participantsListener);
        }
    }
}
