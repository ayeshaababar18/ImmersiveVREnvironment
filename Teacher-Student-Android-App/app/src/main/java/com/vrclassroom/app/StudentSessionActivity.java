package com.vrclassroom.app;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.HashMap;
import java.util.Map;

public class StudentSessionActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "VRClassroomPrefs";
    private static final String PREF_ROOM_CODE = "ActiveRoomCode";
    private static final int DEFAULT_MAX_PARTICIPANTS = 30;

    private FirebaseAuth mAuth;
    private DatabaseReference mDatabase;

    private String roomCode;
    private String teacherName;

    private TextView tvRoomCode;
    private TextView tvConnectedTeacher;
    private TextView tvMuteStatus;
    private TextView tvStudentSessionDetails;
    private TextView tvTeacherBroadcastStatus;
    private MaterialButton btnToggleMic;
    private MaterialButton btnRaiseHand;
    private MaterialButton btnEnterVrClassroom;
    private MaterialButton btnLeaveClass;
    private TextView tvStudentParticipantsLabel;
    private LinearLayout llStudentParticipants;
    private View llParticipantsContainer;

    private DatabaseReference currentSessionRef;
    private ValueEventListener sessionListener;

    private boolean isHandRaised = false;
    private boolean isStudentMuted = false;
    private boolean isTeacherMuteAll = false;
    private boolean hasJoinedSession = true; // Set to true since we only enter here after joining

    private Boolean lastDisplayedMuteState = null;
    private Long lastMuteNoticeAt = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_student_session);

        mAuth = FirebaseAuth.getInstance();
        mDatabase = FirebaseDatabase.getInstance().getReference();

        // Get extras
        roomCode = getIntent().getStringExtra("roomCode");
        teacherName = getIntent().getStringExtra("teacherName");

        if (TextUtils.isEmpty(roomCode)) {
            Toast.makeText(this, "Session code missing", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        // Bind views
        tvRoomCode = findViewById(R.id.tvRoomCode);
        tvConnectedTeacher = findViewById(R.id.tvConnectedTeacher);
        tvMuteStatus = findViewById(R.id.tvMuteStatus);
        tvStudentSessionDetails = findViewById(R.id.tvStudentSessionDetails);
        tvTeacherBroadcastStatus = findViewById(R.id.tvTeacherBroadcastStatus);
        btnToggleMic = findViewById(R.id.btnToggleMic);
        btnRaiseHand = findViewById(R.id.btnRaiseHand);
        btnEnterVrClassroom = findViewById(R.id.btnEnterVrClassroom);
        btnLeaveClass = findViewById(R.id.btnLeaveClass);
        tvStudentParticipantsLabel = findViewById(R.id.tvStudentParticipantsLabel);
        llStudentParticipants = findViewById(R.id.llStudentParticipants);
        llParticipantsContainer = findViewById(R.id.llParticipantsContainer);

        tvRoomCode.setText(getString(R.string.room_code_value, roomCode));
        if (!TextUtils.isEmpty(teacherName)) {
            tvConnectedTeacher.setText(getString(R.string.label_teacher_name, teacherName));
        }

        // Listeners
        View btnBackSession = findViewById(R.id.btnBackSession);
        if (btnBackSession != null) {
            btnBackSession.setOnClickListener(v -> finish());
        }

        btnToggleMic.setOnClickListener(v -> toggleStudentMic());
        btnRaiseHand.setOnClickListener(v -> toggleRaiseHand());
        btnEnterVrClassroom.setOnClickListener(v -> enterVrClassroom());
        btnLeaveClass.setOnClickListener(v -> confirmLeaveCurrentRoom());

        // Attach listener
        attachSessionListener(roomCode);
    }

    private void attachSessionListener(String roomCode) {
        detachSessionListener();
        currentSessionRef = mDatabase.child("sessions").child(roomCode);
        sessionListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists() || !"active".equals(snapshot.child("status").getValue(String.class))) {
                    Toast.makeText(StudentSessionActivity.this, R.string.session_status_closed, Toast.LENGTH_SHORT).show();
                    leaveCurrentRoomLocal();
                    finish();
                    return;
                }

                FirebaseUser currentUser = mAuth.getCurrentUser();
                if (currentUser == null) return;

                Boolean globalMuted = snapshot.child("isMuted").getValue(Boolean.class);
                DataSnapshot participantSnapshot = snapshot.child("participants").child(currentUser.getUid());

                if (Boolean.TRUE.equals(participantSnapshot.child("kicked").getValue(Boolean.class))) {
                    Toast.makeText(StudentSessionActivity.this, R.string.student_removed_by_teacher, Toast.LENGTH_LONG).show();
                    leaveCurrentRoomLocal();
                    finish();
                    return;
                }

                if (participantSnapshot.exists()) {
                    Boolean individualMuted = participantSnapshot.child("isMuted").getValue(Boolean.class);
                    Boolean mutedByTeacher = participantSnapshot.child("mutedByTeacher").getValue(Boolean.class);
                    Boolean handState = participantSnapshot.child("raisedHand").getValue(Boolean.class);
                    Long noticeAt = participantSnapshot.child("muteNoticeAt").getValue(Long.class);

                    isTeacherMuteAll = Boolean.TRUE.equals(globalMuted);
                    isStudentMuted = Boolean.TRUE.equals(individualMuted);
                    isHandRaised = Boolean.TRUE.equals(handState);

                    boolean effectiveMuted = isTeacherMuteAll || isStudentMuted;

                    tvMuteStatus.setText(effectiveMuted
                            ? (isTeacherMuteAll ? R.string.session_status_muted : R.string.student_mic_muted)
                            : R.string.session_status_unmuted);

                    btnToggleMic.setEnabled(!isTeacherMuteAll);
                    btnToggleMic.setText(isStudentMuted ? R.string.btn_unmute_my_mic : R.string.btn_mute_my_mic);
                    btnRaiseHand.setText(isHandRaised ? R.string.btn_lower_hand : R.string.btn_raise_hand);

                    if (noticeAt != null && (lastMuteNoticeAt == null || noticeAt > lastMuteNoticeAt)) {
                        Toast.makeText(
                                StudentSessionActivity.this,
                                Boolean.TRUE.equals(mutedByTeacher)
                                        ? R.string.student_muted_by_teacher
                                        : R.string.student_unmuted_by_teacher,
                                Toast.LENGTH_LONG).show();
                        lastMuteNoticeAt = noticeAt;
                    } else if (lastDisplayedMuteState != null && !lastDisplayedMuteState.equals(effectiveMuted)) {
                        Toast.makeText(StudentSessionActivity.this,
                                effectiveMuted ? R.string.student_mic_muted : R.string.student_mic_unmuted,
                                Toast.LENGTH_SHORT).show();
                    }
                    lastDisplayedMuteState = effectiveMuted;
                }

                if (TextUtils.isEmpty(teacherName)) {
                    teacherName = snapshot.child("teacherName").getValue(String.class);
                    if (!TextUtils.isEmpty(teacherName)) {
                        tvConnectedTeacher.setText(getString(R.string.label_teacher_name, teacherName));
                    }
                }

                DataSnapshot broadcast = snapshot.child("broadcast");
                boolean teacherOnline = Boolean.TRUE.equals(broadcast.child("online").getValue(Boolean.class));
                boolean teacherSharing = Boolean.TRUE.equals(broadcast.child("screenSharing").getValue(Boolean.class));
                tvTeacherBroadcastStatus.setText(teacherSharing
                        ? R.string.student_teacher_screen_live
                        : (teacherOnline ? R.string.student_teacher_audio_live : R.string.student_waiting_for_teacher));

                btnEnterVrClassroom.setEnabled(true);
                btnRaiseHand.setEnabled(true);

                updateStudentSessionDetails(snapshot);
                updateStudentParticipants(snapshot);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) { }
        };
        currentSessionRef.addValueEventListener(sessionListener);
    }

    private void detachSessionListener() {
        if (currentSessionRef != null && sessionListener != null) {
            currentSessionRef.removeEventListener(sessionListener);
        }
    }

    private void updateStudentSessionDetails(DataSnapshot snapshot) {
        Integer maxParticipants = snapshot.child("maxParticipants").getValue(Integer.class);
        int max = maxParticipants != null ? maxParticipants : DEFAULT_MAX_PARTICIPANTS;
        long participantCount = countActiveParticipants(snapshot.child("participants"));
        tvStudentSessionDetails.setText(getString(
                R.string.session_details_student,
                roomCode,
                TextUtils.isEmpty(teacherName) ? "-" : teacherName,
                participantCount,
                max));
    }

    private long countActiveParticipants(DataSnapshot participants) {
        long count = 0;
        for (DataSnapshot participant : participants.getChildren()) {
            if (!participant.child("leftAt").exists()) count++;
        }
        return count;
    }

    private void updateStudentParticipants(DataSnapshot sessionSnapshot) {
        if (llStudentParticipants == null || tvStudentParticipantsLabel == null) return;
        llStudentParticipants.removeAllViews();
        DataSnapshot participants = sessionSnapshot.child("participants");
        if (llParticipantsContainer != null) llParticipantsContainer.setVisibility(View.VISIBLE);
        if (countActiveParticipants(participants) == 0) {
            TextView empty = new TextView(this);
            empty.setText(R.string.participant_roster_empty);
            empty.setTextColor(getResources().getColor(R.color.text_hint));
            empty.setPadding(0, 8, 0, 8);
            llStudentParticipants.addView(empty);
            return;
        }

        for (DataSnapshot participant : participants.getChildren()) {
            Long leftAt = participant.child("leftAt").getValue(Long.class);
            if (leftAt != null) continue;

            String name = participant.child("displayName").getValue(String.class);
            Boolean muted = participant.child("isMuted").getValue(Boolean.class);
            Boolean raised = participant.child("raisedHand").getValue(Boolean.class);
            TextView row = new TextView(this);
            String status = Boolean.TRUE.equals(muted)
                    ? getString(R.string.participant_muted)
                    : getString(R.string.participant_unmuted);
            if (Boolean.TRUE.equals(raised)) {
                status += " - " + getString(R.string.btn_raise_hand);
            }
            row.setText((TextUtils.isEmpty(name) ? "Student" : name) + "  -  " + status);
            row.setTextColor(getResources().getColor(R.color.on_background));
            row.setTextSize(14f);
            row.setPadding(0, 6, 0, 6);
            llStudentParticipants.addView(row);
        }
    }

    private void toggleStudentMic() {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null || TextUtils.isEmpty(roomCode)) {
            Toast.makeText(this, R.string.error_not_authenticated, Toast.LENGTH_SHORT).show();
            return;
        }

        if (isTeacherMuteAll) {
            Toast.makeText(this, R.string.student_mic_locked, Toast.LENGTH_LONG).show();
            return;
        }

        boolean nextMuted = !isStudentMuted;
        Map<String, Object> updates = new HashMap<>();
        updates.put("isMuted", nextMuted);
        updates.put("studentMuted", nextMuted);
        updates.put("mutedByTeacher", false);
        updates.put("lastSeenAt", System.currentTimeMillis());

        btnToggleMic.setEnabled(false);
        mDatabase.child("sessions").child(roomCode).child("participants")
                .child(currentUser.getUid())
                .updateChildren(updates)
                .addOnCompleteListener(task -> {
                    btnToggleMic.setEnabled(true);
                    if (task.isSuccessful()) {
                        Toast.makeText(this,
                                nextMuted ? R.string.student_mic_muted : R.string.student_mic_unmuted,
                                Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(this, R.string.mute_status_failed, Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void toggleRaiseHand() {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null || TextUtils.isEmpty(roomCode)) return;

        isHandRaised = !isHandRaised;
        btnRaiseHand.setEnabled(false);
        mDatabase.child("sessions").child(roomCode).child("participants")
                .child(currentUser.getUid()).child("raisedHand")
                .setValue(isHandRaised)
                .addOnCompleteListener(task -> {
                    btnRaiseHand.setEnabled(true);
                    btnRaiseHand.setText(isHandRaised ? R.string.btn_lower_hand : R.string.btn_raise_hand);
                    Toast.makeText(this, R.string.hand_status_updated, Toast.LENGTH_SHORT).show();
                });
    }

    private void enterVrClassroom() {
        if (TextUtils.isEmpty(roomCode)) return;

        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) return;

        mDatabase.child("users").child(currentUser.getUid()).child("avatarId").get().addOnSuccessListener(snapshot -> {
            String avatarId = snapshot.getValue(String.class);
            if (TextUtils.isEmpty(avatarId)) avatarId = "Avatar Alpha";
            final String selectedAvatar = avatarId;
            btnEnterVrClassroom.setEnabled(false);
            btnEnterVrClassroom.setText(R.string.preparing_vr_classroom);
            UnityTokenProvider.requestToken(new UnityTokenProvider.Callback() {
                @Override
                public void onSuccess(@androidx.annotation.NonNull String customToken) {
                    btnEnterVrClassroom.setEnabled(true);
                    btnEnterVrClassroom.setText(R.string.btn_enter_vr_classroom);
                    Intent launchIntent = UnityBridge.createLaunchIntent(
                            StudentSessionActivity.this, roomCode, currentUser.getUid(), false,
                            teacherName, selectedAvatar, customToken);
                    if (launchIntent != null) {
                        try {
                            startActivity(launchIntent);
                        } catch (android.content.ActivityNotFoundException | SecurityException launchError) {
                            Toast.makeText(StudentSessionActivity.this, R.string.error_unity_app_not_installed, Toast.LENGTH_LONG).show();
                        }
                    } else {
                        Toast.makeText(StudentSessionActivity.this,
                                R.string.error_unity_app_not_installed, Toast.LENGTH_LONG).show();
                    }
                }

                @Override
                public void onFailure(@androidx.annotation.NonNull Exception error) {
                    btnEnterVrClassroom.setEnabled(true);
                    btnEnterVrClassroom.setText(R.string.btn_enter_vr_classroom);
                    Toast.makeText(StudentSessionActivity.this,
                            R.string.unity_token_failed, Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    private void confirmLeaveCurrentRoom() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.leave_class_confirm_title)
                .setMessage(R.string.leave_class_confirm_message)
                .setPositiveButton(R.string.btn_confirm, (dialog, which) -> {
                    leaveCurrentRoom();
                    Toast.makeText(this, R.string.leave_class_success, Toast.LENGTH_SHORT).show();
                    finish();
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void leaveCurrentRoom() {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser != null && !TextUtils.isEmpty(roomCode)) {
            Map<String, Object> leaveUpdate = new HashMap<>();
            long leftAt = System.currentTimeMillis();
            leaveUpdate.put("leftAt", leftAt);
            mDatabase.child("sessions").child(roomCode).child("participants")
                    .child(currentUser.getUid()).updateChildren(leaveUpdate);
            mDatabase.child("attendance").child(roomCode).child(currentUser.getUid())
                    .updateChildren(leaveUpdate);
        }
        leaveCurrentRoomLocal();
    }

    private void leaveCurrentRoomLocal() {
        hasJoinedSession = false;
        SharedPreferences.Editor editor = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit();
        editor.remove(PREF_ROOM_CODE);
        editor.apply();
        detachSessionListener();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        detachSessionListener();
    }
}
