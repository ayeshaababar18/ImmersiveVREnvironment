package com.vrclassroom.app;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class StudentHomeActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "vr_classroom_session";
    private static final String PREF_ROOM_CODE = "last_room_code";
    private static final int DEFAULT_MAX_PARTICIPANTS = 30;

    private FirebaseAuth mAuth;
    private DatabaseReference mDatabase;

    private TextView tvWelcome;
    private TextView tvConnectedLabel;
    private TextView tvConnectedTeacher;
    private TextView tvMuteStatus;
    private TextView tvStudentAvatar;
    private TextView tvStudentSessionDetails;
    private TextView tvStudentParticipantsLabel;
    private LinearLayout llStudentParticipants;
    private ImageView ivHero;
    private TextInputLayout tilRoomCode;
    private TextInputEditText etRoomCode;
    private MaterialButton btnVerifyCode;
    private MaterialButton btnEnterVrClassroom;
    private MaterialButton btnLeaveClass;
    private MaterialButton btnToggleMic;
    private MaterialButton btnEditProfile;
    private MaterialButton btnRaiseHand;
    private MaterialButton btnLogout;
    private ProgressBar progressBar;

    private LinearLayout navHome;
    private LinearLayout navProfile;
    private LinearLayout navLogout;

    private String currentRoomCode;
    private String currentTeacherName;
    private boolean isHandRaised;
    private boolean isStudentMuted = false;
    private boolean isTeacherMuteAll = false;
    private boolean hasJoinedSession = false;
    private Boolean lastDisplayedMuteState = null;
    private Long lastMuteNoticeAt = null;
    private String lastSessionStatus = null;
    private DatabaseReference currentSessionRef;
    private ValueEventListener sessionListener;

    // Class enrollment fields
    private LinearLayout llMyClasses;
    private TextView tvNoEnrolledClasses;
    private final List<DatabaseReference> classRefs = new ArrayList<>();
    private final List<ValueEventListener> classListeners = new ArrayList<>();
    private final Map<String, String> lastClassStatuses = new HashMap<>();
    private ValueEventListener enrollmentListener;
    private DatabaseReference enrollmentRef;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_student_home);

        mAuth = FirebaseAuth.getInstance();
        mDatabase = FirebaseDatabase.getInstance().getReference();

        initViews();
        setupClickListeners();
        loadWelcomeMessage();
        loadEnrolledClasses();
        restorePreviousSessionIfActive();
    }

    private void initViews() {
        tvWelcome = findViewById(R.id.tvWelcome);
        tvConnectedLabel = findViewById(R.id.tvConnectedLabel);
        tvConnectedTeacher = findViewById(R.id.tvConnectedTeacher);
        tvMuteStatus = findViewById(R.id.tvMuteStatus);
        tvStudentAvatar = findViewById(R.id.tvStudentAvatar);
        tvStudentSessionDetails = findViewById(R.id.tvStudentSessionDetails);
        tvStudentParticipantsLabel = findViewById(R.id.tvStudentParticipantsLabel);
        llStudentParticipants = findViewById(R.id.llStudentParticipants);
        ivHero = findViewById(R.id.ivHero);
        tilRoomCode = findViewById(R.id.tilRoomCode);
        etRoomCode = findViewById(R.id.etRoomCode);
        btnVerifyCode = findViewById(R.id.btnVerifyCode);
        btnEnterVrClassroom = findViewById(R.id.btnEnterVrClassroom);
        btnLeaveClass = findViewById(R.id.btnLeaveClass);
        btnToggleMic = findViewById(R.id.btnToggleMic);
        btnEditProfile = findViewById(R.id.btnEditProfile);
        btnRaiseHand = findViewById(R.id.btnRaiseHand);
        btnLogout = findViewById(R.id.btnTopLogout);
        progressBar = findViewById(R.id.progressBar);
        
        navHome = findViewById(R.id.navHome);
        navProfile = findViewById(R.id.navProfile);
        navLogout = findViewById(R.id.navLogout);
        llMyClasses = findViewById(R.id.llMyClasses);
        tvNoEnrolledClasses = findViewById(R.id.tvNoEnrolledClasses);

        btnEnterVrClassroom.setEnabled(false);
        btnRaiseHand.setEnabled(false);
        btnVerifyCode.setEnabled(true);
        tvConnectedLabel.setVisibility(View.GONE);
        tvConnectedTeacher.setVisibility(View.GONE);
        tvMuteStatus.setVisibility(View.GONE);
        tvStudentSessionDetails.setVisibility(View.GONE);
        tvStudentParticipantsLabel.setVisibility(View.GONE);
        llStudentParticipants.setVisibility(View.GONE);
        btnToggleMic.setVisibility(View.GONE);
        btnToggleMic.setEnabled(false);
        btnLeaveClass.setVisibility(View.GONE);
    }

    private void setupClickListeners() {
        btnVerifyCode.setOnClickListener(v -> verifyRoomCode());
        btnEnterVrClassroom.setOnClickListener(v -> enterVrClassroom());
        btnLeaveClass.setOnClickListener(v -> confirmLeaveCurrentRoom());
        btnToggleMic.setOnClickListener(v -> toggleStudentMic());
        btnRaiseHand.setOnClickListener(v -> toggleRaiseHand());
        btnEditProfile.setOnClickListener(v -> startActivity(new Intent(StudentHomeActivity.this, ProfileEditActivity.class)));
        btnLogout.setOnClickListener(v -> {
            leaveCurrentRoom();
            mAuth.signOut();
            Intent intent = new Intent(StudentHomeActivity.this, LoginActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
        });

        if (navHome != null) {
            navHome.setOnClickListener(v -> {
                // Already on home, do nothing or scroll to top
            });
        }
        if (navProfile != null) {
            navProfile.setOnClickListener(v -> startActivity(new Intent(StudentHomeActivity.this, ProfileEditActivity.class)));
        }
        if (navLogout != null) {
            navLogout.setOnClickListener(v -> {
                leaveCurrentRoom();
                mAuth.signOut();
                Intent intent = new Intent(StudentHomeActivity.this, LoginActivity.class);
                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(intent);
                finish();
            });
        }
    }

    private void loadWelcomeMessage() {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser != null) {
            String displayName = currentUser.getDisplayName();
            String welcomeName = !TextUtils.isEmpty(displayName) ? displayName : currentUser.getEmail();
            tvWelcome.setText(getString(R.string.student_home_welcome) + "\n" + welcomeName);
            loadStudentProfile(currentUser.getUid());
        }
    }

    // =========================================================================
    // Room Code Verification
    // =========================================================================

    private void verifyRoomCode() {
        if (!NetworkUtils.isOnline(this)) {
            Toast.makeText(this, R.string.error_offline, Toast.LENGTH_SHORT).show();
            return;
        }

        tilRoomCode.setError(null);
        String roomCode = etRoomCode.getText() != null ? etRoomCode.getText().toString().trim() : "";

        if (TextUtils.isEmpty(roomCode) || roomCode.length() != 6) {
            tilRoomCode.setError(getString(R.string.error_invalid_room_code));
            etRoomCode.requestFocus();
            return;
        }

        showLoading(true);

        mDatabase.child("sessions").child(roomCode)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (!snapshot.exists()) {
                            showLoading(false);
                            clearVerifiedRoomUi();
                            Toast.makeText(StudentHomeActivity.this, R.string.error_room_not_found, Toast.LENGTH_SHORT).show();
                            return;
                        }

                        String status = snapshot.child("status").getValue(String.class);
                        if (!isSessionActive(status)) {
                            showLoading(false);
                            clearVerifiedRoomUi();
                            Toast.makeText(StudentHomeActivity.this, R.string.error_room_expired, Toast.LENGTH_SHORT).show();
                            return;
                        }

                        long participantCount = snapshot.child("participants").getChildrenCount();
                        Integer maxParticipants = snapshot.child("maxParticipants").getValue(Integer.class);
                        int max = maxParticipants != null ? maxParticipants : DEFAULT_MAX_PARTICIPANTS;
                        FirebaseUser currentUser = mAuth.getCurrentUser();
                        boolean alreadyJoined = currentUser != null
                                && snapshot.child("participants").child(currentUser.getUid()).exists();
                        if (!alreadyJoined && participantCount >= max) {
                            showLoading(false);
                            clearVerifiedRoomUi();
                            Toast.makeText(StudentHomeActivity.this, R.string.error_room_full, Toast.LENGTH_SHORT).show();
                            return;
                        }

                        String teacherId = snapshot.child("teacherId").getValue(String.class);
                        if (TextUtils.isEmpty(teacherId)) {
                            showLoading(false);
                            Toast.makeText(StudentHomeActivity.this, R.string.error_join_failed, Toast.LENGTH_SHORT).show();
                            return;
                        }

                        mDatabase.child("users").child(teacherId)
                                .addListenerForSingleValueEvent(new ValueEventListener() {
                                    @Override
                                    public void onDataChange(@NonNull DataSnapshot teacherSnapshot) {
                                        showLoading(false);
                                        currentRoomCode = roomCode;

                                        String teacherName = teacherSnapshot.child("fullName").getValue(String.class);
                                        if (TextUtils.isEmpty(teacherName)) {
                                            teacherName = teacherSnapshot.child("displayName").getValue(String.class);
                                        }
                                        if (TextUtils.isEmpty(teacherName)) {
                                            teacherName = teacherSnapshot.child("email").getValue(String.class);
                                        }
                                        if (TextUtils.isEmpty(teacherName)) {
                                            teacherName = getString(R.string.teacher_dashboard_title);
                                        }

                                        currentTeacherName = teacherName;

                                        // Show verified room UI
                                        tvConnectedLabel.setVisibility(View.VISIBLE);
                                        tvConnectedTeacher.setVisibility(View.VISIBLE);
                                        tvMuteStatus.setVisibility(View.VISIBLE);
                                        tvConnectedTeacher.setText(teacherName);
                                        btnEnterVrClassroom.setEnabled(true);
                                        btnLeaveClass.setVisibility(View.VISIBLE);
                                        // Don't enable raise hand until student actually joins
                                        btnRaiseHand.setEnabled(false);
                                        rememberSession(roomCode);
                                        attachSessionListener(roomCode);
                                        updateStudentSessionDetails(snapshot);

                                        // Automatically join the student as a participant
                                        autoJoinAsParticipant(roomCode);

                                        Toast.makeText(StudentHomeActivity.this, "Room code verified", Toast.LENGTH_SHORT).show();
                                    }

                                    @Override
                                    public void onCancelled(@NonNull DatabaseError error) {
                                        showLoading(false);
                                        Toast.makeText(StudentHomeActivity.this,
                                                getString(R.string.error_db),
                                                Toast.LENGTH_SHORT).show();
                                    }
                                });
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        showLoading(false);
                        Toast.makeText(StudentHomeActivity.this,
                                getString(R.string.error_db),
                                Toast.LENGTH_SHORT).show();
                    }
                });
    }

    // =========================================================================
    // Auto-Join: Add student to participants immediately after verification
    // =========================================================================

    private void autoJoinAsParticipant(String roomCode) {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) return;

        // Fetch the real name from the users database node
        mDatabase.child("users").child(currentUser.getUid()).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot userSnapshot) {
                // Priority: DB fullName > Firebase Auth displayName > email
                String name = null;
                if (userSnapshot.exists()) {
                    name = userSnapshot.child("fullName").getValue(String.class);
                }
                if (TextUtils.isEmpty(name)) {
                    name = currentUser.getDisplayName();
                }
                if (TextUtils.isEmpty(name)) {
                    name = currentUser.getEmail();
                }
                if (TextUtils.isEmpty(name)) {
                    name = "Student";
                }

                Map<String, Object> participantData = new HashMap<>();
                participantData.put("displayName", name);
                participantData.put("avatarId", userSnapshot.child("avatarId").getValue(String.class));
                participantData.put("isMuted", false);
                participantData.put("studentMuted", false);
                participantData.put("mutedByTeacher", false);
                participantData.put("raisedHand", false);
                participantData.put("lastSeenAt", System.currentTimeMillis());
                participantData.put("joinedAt", System.currentTimeMillis());

                mDatabase.child("sessions").child(roomCode).child("participants").child(currentUser.getUid())
                        .updateChildren(participantData)
                        .addOnCompleteListener(task -> {
                            if (task.isSuccessful()) {
                                hasJoinedSession = true;
                                btnRaiseHand.setEnabled(true);
                            }
                        });
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) { }
        });
    }

    // =========================================================================
    // Enter VR Classroom (Launch Unity)
    // =========================================================================

    private void enterVrClassroom() {
        if (TextUtils.isEmpty(currentRoomCode)) {
            Toast.makeText(this, R.string.error_invalid_room_code, Toast.LENGTH_SHORT).show();
            return;
        }

        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) {
            Toast.makeText(this, R.string.error_not_authenticated, Toast.LENGTH_SHORT).show();
            return;
        }

        // If somehow not yet joined, join first then launch
        if (!hasJoinedSession) {
            mDatabase.child("users").child(currentUser.getUid()).addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot userSnapshot) {
                    String name = null;
                    if (userSnapshot.exists()) {
                        name = userSnapshot.child("fullName").getValue(String.class);
                    }
                    if (TextUtils.isEmpty(name)) {
                        name = currentUser.getDisplayName();
                    }
                    if (TextUtils.isEmpty(name)) {
                        name = currentUser.getEmail();
                    }
                    if (TextUtils.isEmpty(name)) {
                        name = "Student";
                    }

                    Map<String, Object> participantData = new HashMap<>();
                    participantData.put("displayName", name);
                    participantData.put("avatarId", userSnapshot.child("avatarId").getValue(String.class));
                    participantData.put("isMuted", false);
                    participantData.put("studentMuted", false);
                    participantData.put("mutedByTeacher", false);
                    participantData.put("raisedHand", isHandRaised);
                    participantData.put("lastSeenAt", System.currentTimeMillis());
                    participantData.put("joinedAt", System.currentTimeMillis());

                    mDatabase.child("sessions").child(currentRoomCode).child("participants").child(currentUser.getUid())
                            .updateChildren(participantData)
                            .addOnCompleteListener(task -> {
                                hasJoinedSession = true;
                                btnRaiseHand.setEnabled(true);
                                launchUnity(currentUser);
                            });
                }

                @Override
                public void onCancelled(@NonNull DatabaseError error) {
                    Toast.makeText(StudentHomeActivity.this, R.string.error_db, Toast.LENGTH_SHORT).show();
                }
            });
        } else {
            launchUnity(currentUser);
        }
    }

    private void launchUnity(FirebaseUser currentUser) {
        Intent launchIntent = UnityBridge.createLaunchIntent(
                this,
                currentRoomCode,
                currentUser.getUid(),
                false,
                currentTeacherName,
                0
        );
        if (launchIntent != null) {
            startActivity(launchIntent);
        } else {
            Toast.makeText(this, R.string.error_unity_app_not_installed, Toast.LENGTH_LONG).show();
        }
    }

    // =========================================================================
    // Raise Hand
    // =========================================================================

    private void toggleRaiseHand() {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null || TextUtils.isEmpty(currentRoomCode)) return;

        // Block raise hand if not yet joined as a participant
        if (!hasJoinedSession) {
            Toast.makeText(this, "Please wait, joining session...", Toast.LENGTH_SHORT).show();
            return;
        }

        isHandRaised = !isHandRaised;
        btnRaiseHand.setEnabled(false);
        mDatabase.child("sessions").child(currentRoomCode).child("participants")
                .child(currentUser.getUid()).child("raisedHand")
                .setValue(isHandRaised)
                .addOnCompleteListener(task -> {
                    btnRaiseHand.setEnabled(true);
                    btnRaiseHand.setText(isHandRaised ? R.string.btn_lower_hand : R.string.btn_raise_hand);
                    Toast.makeText(this, R.string.hand_status_updated, Toast.LENGTH_SHORT).show();
                });
    }

    private void toggleStudentMic() {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null || TextUtils.isEmpty(currentRoomCode) || !hasJoinedSession) {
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
        mDatabase.child("sessions").child(currentRoomCode).child("participants")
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

    // =========================================================================
    // Session Listener (mute status, session closed, etc.)
    // =========================================================================

    private void attachSessionListener(String roomCode) {
        detachSessionListener();
        currentSessionRef = mDatabase.child("sessions").child(roomCode);
        sessionListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists() || !isSessionActive(snapshot.child("status").getValue(String.class))) {
                    String status = snapshot.child("status").getValue(String.class);
                    clearVerifiedRoomUi();
                    Toast.makeText(
                            StudentHomeActivity.this,
                            "closed".equals(status) ? R.string.session_status_closed : R.string.error_room_expired,
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                FirebaseUser currentUser = mAuth.getCurrentUser();
                Boolean globalMuted = snapshot.child("isMuted").getValue(Boolean.class);
                DataSnapshot participantSnapshot = currentUser != null
                        ? snapshot.child("participants").child(currentUser.getUid())
                        : null;
                Boolean individualMuted = participantSnapshot != null
                        ? participantSnapshot.child("isMuted").getValue(Boolean.class)
                        : null;
                Boolean mutedByTeacher = participantSnapshot != null
                        ? participantSnapshot.child("mutedByTeacher").getValue(Boolean.class)
                        : null;
                Long noticeAt = participantSnapshot != null
                        ? participantSnapshot.child("muteNoticeAt").getValue(Long.class)
                        : null;

                isTeacherMuteAll = Boolean.TRUE.equals(globalMuted);
                isStudentMuted = Boolean.TRUE.equals(individualMuted);
                boolean effectiveMuted = isTeacherMuteAll || isStudentMuted;

                tvMuteStatus.setText(effectiveMuted
                        ? (isTeacherMuteAll ? R.string.session_status_muted : R.string.student_mic_muted)
                        : R.string.session_status_unmuted);
                btnToggleMic.setVisibility(View.VISIBLE);
                btnToggleMic.setEnabled(hasJoinedSession && !isTeacherMuteAll);
                btnToggleMic.setText(isStudentMuted ? R.string.btn_unmute_my_mic : R.string.btn_mute_my_mic);

                if (noticeAt != null && (lastMuteNoticeAt == null || noticeAt > lastMuteNoticeAt)) {
                    Toast.makeText(
                            StudentHomeActivity.this,
                            Boolean.TRUE.equals(mutedByTeacher)
                                    ? R.string.student_muted_by_teacher
                                    : R.string.student_unmuted_by_teacher,
                            Toast.LENGTH_LONG).show();
                    lastMuteNoticeAt = noticeAt;
                } else if (lastDisplayedMuteState != null && !lastDisplayedMuteState.equals(effectiveMuted)) {
                    Toast.makeText(StudentHomeActivity.this,
                            effectiveMuted ? R.string.student_mic_muted : R.string.student_mic_unmuted,
                            Toast.LENGTH_SHORT).show();
                }
                lastDisplayedMuteState = effectiveMuted;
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
        currentSessionRef = null;
        sessionListener = null;
    }

    // =========================================================================
    // Session Persistence
    // =========================================================================

    private void restorePreviousSessionIfActive() {
        String roomCode = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getString(PREF_ROOM_CODE, "");
        if (TextUtils.isEmpty(roomCode)) return;
        etRoomCode.setText(roomCode);
        verifyRoomCode();
        Toast.makeText(this, R.string.session_restored, Toast.LENGTH_SHORT).show();
    }

    private void rememberSession(String roomCode) {
        SharedPreferences.Editor editor = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit();
        editor.putString(PREF_ROOM_CODE, roomCode);
        editor.apply();
    }

    private void clearStoredSession() {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().remove(PREF_ROOM_CODE).apply();
    }

    private void leaveCurrentRoom() {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser != null && !TextUtils.isEmpty(currentRoomCode)) {
            mDatabase.child("sessions").child(currentRoomCode).child("participants").child(currentUser.getUid()).removeValue();
        }
        hasJoinedSession = false;
        clearStoredSession();
        detachSessionListener();
    }

    private void confirmLeaveCurrentRoom() {
        if (TextUtils.isEmpty(currentRoomCode)) return;
        new AlertDialog.Builder(this)
                .setTitle(R.string.leave_class_confirm_title)
                .setMessage(R.string.leave_class_confirm_message)
                .setPositiveButton(R.string.btn_confirm, (dialog, which) -> {
                    leaveCurrentRoom();
                    clearVerifiedRoomUi();
                    Toast.makeText(this, R.string.leave_class_success, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    private void showLoading(boolean isLoading) {
        progressBar.setVisibility(isLoading ? ProgressBar.VISIBLE : ProgressBar.GONE);
        btnVerifyCode.setEnabled(!isLoading);
        if (!TextUtils.isEmpty(currentRoomCode)) {
            btnEnterVrClassroom.setEnabled(!isLoading);
            if (hasJoinedSession) {
                btnRaiseHand.setEnabled(!isLoading);
            }
        }
    }

    private void clearVerifiedRoomUi() {
        currentRoomCode = null;
        currentTeacherName = null;
        hasJoinedSession = false;
        tvConnectedLabel.setVisibility(View.GONE);
        tvConnectedTeacher.setVisibility(View.GONE);
        tvMuteStatus.setVisibility(View.GONE);
        tvStudentSessionDetails.setVisibility(View.GONE);
        tvStudentParticipantsLabel.setVisibility(View.GONE);
        llStudentParticipants.setVisibility(View.GONE);
        llStudentParticipants.removeAllViews();
        btnEnterVrClassroom.setEnabled(false);
        btnLeaveClass.setVisibility(View.GONE);
        btnToggleMic.setVisibility(View.GONE);
        btnToggleMic.setEnabled(false);
        btnRaiseHand.setEnabled(false);
        btnRaiseHand.setText(R.string.btn_raise_hand);
        lastDisplayedMuteState = null;
        lastMuteNoticeAt = null;
        lastSessionStatus = null;
        clearStoredSession();
        detachSessionListener();
    }

    private void updateStudentSessionDetails(DataSnapshot snapshot) {
        if (tvStudentSessionDetails == null || TextUtils.isEmpty(currentRoomCode)) return;
        Integer maxParticipants = snapshot.child("maxParticipants").getValue(Integer.class);
        int max = maxParticipants != null ? maxParticipants : DEFAULT_MAX_PARTICIPANTS;
        long participantCount = snapshot.child("participants").getChildrenCount();
        tvStudentSessionDetails.setVisibility(View.VISIBLE);
        tvStudentSessionDetails.setText(getString(
                R.string.session_details_student,
                currentRoomCode,
                TextUtils.isEmpty(currentTeacherName) ? "-" : currentTeacherName,
                participantCount,
                max));
    }

    private void updateStudentParticipants(DataSnapshot sessionSnapshot) {
        if (llStudentParticipants == null || tvStudentParticipantsLabel == null) return;
        llStudentParticipants.removeAllViews();
        DataSnapshot participants = sessionSnapshot.child("participants");
        tvStudentParticipantsLabel.setVisibility(View.VISIBLE);
        llStudentParticipants.setVisibility(View.VISIBLE);
        if (!participants.hasChildren()) {
            TextView empty = new TextView(this);
            empty.setText(R.string.participant_roster_empty);
            empty.setTextColor(getResources().getColor(R.color.text_hint));
            empty.setPadding(0, 8, 0, 8);
            llStudentParticipants.addView(empty);
            return;
        }

        for (DataSnapshot participant : participants.getChildren()) {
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

    private void loadStudentProfile(String uid) {
        mDatabase.child("users").child(uid).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                String avatarId = snapshot.child("avatarId").getValue(String.class);
                if (TextUtils.isEmpty(avatarId)) {
                    avatarId = "No avatar selected";
                }
                tvStudentAvatar.setText(getString(R.string.label_selected_avatar) + ": " + avatarId);
                ivHero.setImageResource(getAvatarIcon(avatarId));
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
            }
        });
    }

    private int getAvatarIcon(String avatarId) {
        if ("Avatar Alpha".equals(avatarId)) return android.R.drawable.ic_menu_myplaces;
        if ("Avatar Beta".equals(avatarId)) return android.R.drawable.ic_menu_compass;
        if ("Avatar Gamma".equals(avatarId)) return android.R.drawable.ic_menu_gallery;
        if ("Avatar Delta".equals(avatarId)) return android.R.drawable.ic_menu_manage;
        return android.R.drawable.sym_def_app_icon;
    }

    private boolean isSessionActive(String status) {
        return TextUtils.isEmpty(status) || "active".equals(status) || "waiting".equals(status);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        detachSessionListener();
        detachEnrollmentListeners();
    }

    // =========================================================================
    // Enrolled Classes & Real-time Listeners
    // =========================================================================

    private void loadEnrolledClasses() {
        FirebaseUser user = mAuth.getCurrentUser();
        if (user == null) return;
        enrollmentRef = mDatabase.child("enrollments").child(user.getUid());
        enrollmentListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                detachClassListeners();
                llMyClasses.removeAllViews();
                if (!snapshot.exists() || !snapshot.hasChildren()) {
                    tvNoEnrolledClasses.setVisibility(View.VISIBLE);
                    return;
                }
                tvNoEnrolledClasses.setVisibility(View.GONE);
                for (DataSnapshot entry : snapshot.getChildren()) {
                    String classId = entry.getKey();
                    attachClassListener(classId);
                }
            }
            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        enrollmentRef.addValueEventListener(enrollmentListener);
    }

    private void attachClassListener(String classId) {
        DatabaseReference ref = mDatabase.child("classes").child(classId);
        ValueEventListener listener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snap) {
                if (!snap.exists()) {
                    View old = llMyClasses.findViewWithTag(classId);
                    if (old != null) llMyClasses.removeView(old);
                    lastClassStatuses.remove(classId);
                    return;
                }
                // Remove old card for this class if exists
                View old = llMyClasses.findViewWithTag(classId);
                if (old != null) llMyClasses.removeView(old);

                String name = snap.child("name").getValue(String.class);
                String status = snap.child("status").getValue(String.class);
                String teacherId = snap.child("teacherId").getValue(String.class);
                String sessionCode = snap.child("activeSessionCode").getValue(String.class);
                boolean isLive = "in_session".equals(status);

                View card = getLayoutInflater().inflate(R.layout.item_enrolled_class, llMyClasses, false);
                card.setTag(classId);
                TextView tvName = card.findViewById(R.id.tvClassName);
                TextView tvBadge = card.findViewById(R.id.tvClassStatusBadge);
                TextView tvTeacher = card.findViewById(R.id.tvTeacherName);
                MaterialButton btnJoin = card.findViewById(R.id.btnJoinClass);

                tvName.setText(name != null ? name : classId);
                tvBadge.setText(isLive ? R.string.status_in_session : R.string.status_idle);
                tvBadge.setTextColor(getResources().getColor(isLive ? R.color.color_live : R.color.color_idle));

                // Load teacher name
                if (!TextUtils.isEmpty(teacherId)) {
                    mDatabase.child("users").child(teacherId).child("fullName")
                            .addListenerForSingleValueEvent(new ValueEventListener() {
                                @Override
                                public void onDataChange(@NonNull DataSnapshot s) {
                                    String tName = s.getValue(String.class);
                                    tvTeacher.setText(getString(R.string.label_teacher_name, tName != null ? tName : "Unknown"));
                                }
                                @Override
                                public void onCancelled(@NonNull DatabaseError e) {}
                            });
                }

                if (isLive && !TextUtils.isEmpty(sessionCode)) {
                    btnJoin.setVisibility(View.VISIBLE);
                    btnJoin.setOnClickListener(v -> joinFromClass(sessionCode));
                    
                    // Show notification toast ONLY when transitioning to live status
                    String lastStatus = lastClassStatuses.get(classId);
                    if (lastStatus != null && !"in_session".equals(lastStatus)) {
                        Toast.makeText(StudentHomeActivity.this,
                                getString(R.string.notification_class_started_message, name != null ? name : "Class"),
                                Toast.LENGTH_LONG).show();
                    }
                } else {
                    btnJoin.setVisibility(View.GONE);
                }

                lastClassStatuses.put(classId, status != null ? status : "");
                llMyClasses.addView(card);
            }
            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        ref.addValueEventListener(listener);
        classRefs.add(ref);
        classListeners.add(listener);
    }

    private void joinFromClass(String sessionCode) {
        etRoomCode.setText(sessionCode);
        verifyRoomCode();
    }

    private void detachClassListeners() {
        for (int i = 0; i < classRefs.size(); i++) {
            classRefs.get(i).removeEventListener(classListeners.get(i));
        }
        classRefs.clear();
        classListeners.clear();
    }

    private void detachEnrollmentListeners() {
        detachClassListeners();
        if (enrollmentRef != null && enrollmentListener != null) {
            enrollmentRef.removeEventListener(enrollmentListener);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser != null) {
            loadStudentProfile(currentUser.getUid());
        }
    }
}
