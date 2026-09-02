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
    private View llParticipantsContainer;
    private ImageView ivHero;
    private TextInputLayout tilRoomCode;
    private TextInputEditText etRoomCode;
    private MaterialButton btnVerifyCode;
    private MaterialButton btnEnterVrClassroom;
    private MaterialButton btnLeaveClass;
    private MaterialButton btnToggleMic;
    private MaterialButton btnEditProfile;
    private MaterialButton btnRaiseHand;
    private View raiseHandContainer;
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
    private final Map<String, Boolean> classExpanded = new HashMap<>();
    private ValueEventListener enrollmentListener;
    private DatabaseReference enrollmentRef;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_student_home);

        UiMotion.animateEntrance(findViewById(R.id.cardJoinSession), 60L);
        UiMotion.animateEntrance(findViewById(R.id.llMyClasses), 140L);
        UiMotion.addPressFeedback(findViewById(android.R.id.content));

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
        llParticipantsContainer = findViewById(R.id.llParticipantsContainer);
        ivHero = findViewById(R.id.ivHero);
        tilRoomCode = findViewById(R.id.tilRoomCode);
        etRoomCode = findViewById(R.id.etRoomCode);
        btnVerifyCode = findViewById(R.id.btnVerifyCode);
        btnEnterVrClassroom = findViewById(R.id.btnEnterVrClassroom);
        btnToggleMic = findViewById(R.id.btnToggleMic);
        btnEditProfile = findViewById(R.id.btnEditProfile);
        btnRaiseHand = findViewById(R.id.btnRaiseHand);
        raiseHandContainer = findViewById(R.id.raiseHandContainer);
        btnLeaveClass = findViewById(R.id.btnLeaveClass);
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
        if (llParticipantsContainer != null) llParticipantsContainer.setVisibility(View.GONE);
        btnToggleMic.setVisibility(View.GONE);
        btnToggleMic.setEnabled(false);
        btnLeaveClass.setVisibility(View.GONE);
        raiseHandContainer.setVisibility(View.GONE);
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

        // Edge case: If already in a room and joining a different one, leave the current one first
        if (currentRoomCode != null && !currentRoomCode.equals(roomCode)) {
            leaveCurrentRoom();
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

                        FirebaseUser currentUserForKick = mAuth.getCurrentUser();
                if (currentUserForKick != null) {
                    DataSnapshot participant = snapshot.child("participants").child(currentUserForKick.getUid());
                    Boolean kicked = participant.child("kicked").getValue(Boolean.class);
                    Long kickedAt = participant.child("kickedAt").getValue(Long.class);
                    if (Boolean.TRUE.equals(kicked) && (kickedAt == null || System.currentTimeMillis() - kickedAt < 300000L)) {
                        Toast.makeText(StudentHomeActivity.this, "You were temporarily removed from this class.", Toast.LENGTH_LONG).show();
                        return;
                    }
                }

                String status = snapshot.child("status").getValue(String.class);
                        if (!isSessionActive(status)) {
                            showLoading(false);
                            clearVerifiedRoomUi();
                            Toast.makeText(StudentHomeActivity.this, R.string.error_room_expired, Toast.LENGTH_SHORT).show();
                            return;
                        }

                        long participantCount = countActiveParticipants(snapshot.child("participants"));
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

                        String classId = snapshot.child("classId").getValue(String.class);
                        if (!TextUtils.isEmpty(classId) && currentUser != null) {
                            mDatabase.child("classes").child(classId).child("enrolledStudents")
                                    .child(currentUser.getUid()).get()
                                    .addOnSuccessListener(enrollment -> {
                                        if (!enrollment.exists()) {
                                            showLoading(false);
                                            clearVerifiedRoomUi();
                                            Toast.makeText(StudentHomeActivity.this,
                                                    R.string.error_class_access_denied,
                                                    Toast.LENGTH_LONG).show();
                                            return;
                                        }
                                        continueVerifiedSession(roomCode, teacherId);
                                    })
                                    .addOnFailureListener(error -> {
                                        showLoading(false);
                                        Toast.makeText(StudentHomeActivity.this,
                                                R.string.error_db, Toast.LENGTH_SHORT).show();
                                    });
                        } else {
                            continueVerifiedSession(roomCode, teacherId);
                        }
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

    private void continueVerifiedSession(String roomCode, String teacherId) {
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
                        rememberSession(roomCode);
                        autoJoinAsParticipant(roomCode);
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        showLoading(false);
                        Toast.makeText(StudentHomeActivity.this,
                                getString(R.string.error_db), Toast.LENGTH_SHORT).show();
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

                // Record the active participant and permanent attendance in one
                // atomic write. Leaving only changes the active participant node.
                Map<String, Object> attendanceUpdates = new HashMap<>();
                attendanceUpdates.put("sessions/" + roomCode + "/participants/" + currentUser.getUid(), participantData);
                attendanceUpdates.put("sessions/" + roomCode + "/participantHistory/" + currentUser.getUid(),
                        new HashMap<>(participantData));
                attendanceUpdates.put("attendance/" + roomCode + "/" + currentUser.getUid(),
                        new HashMap<>(participantData));

                mDatabase.child("sessions").child(roomCode).child("participants").child(currentUser.getUid()).setValue(participantData)
                        .addOnCompleteListener(task -> {
                            showLoading(false);
                            if (task.isSuccessful()) {
                                    // Admission succeeded; persist history/attendance without blocking entry.
                                    mDatabase.updateChildren(attendanceUpdates);
                                hasJoinedSession = true;
                                mDatabase.child("sessions").child(roomCode).child("participants").child(currentUser.getUid()).onDisconnect().removeValue();
                                Intent intent = new Intent(StudentHomeActivity.this, StudentSessionActivity.class);
                                intent.putExtra("roomCode", roomCode);
                                intent.putExtra("teacherName", currentTeacherName);
                                startActivity(intent);
                            } else {
                                Toast.makeText(StudentHomeActivity.this, R.string.error_join_failed, Toast.LENGTH_SHORT).show();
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

                    Map<String, Object> attendanceUpdates = new HashMap<>();
                    attendanceUpdates.put("sessions/" + currentRoomCode + "/participants/" + currentUser.getUid(),
                            participantData);
                    attendanceUpdates.put("sessions/" + currentRoomCode + "/participantHistory/" + currentUser.getUid(),
                            new HashMap<>(participantData));

                    mDatabase.child("sessions").child(currentRoomCode).child("participants").child(currentUser.getUid()).setValue(participantData)
                            .addOnCompleteListener(task -> {
                                if (task.isSuccessful()) {
                                        // Admission succeeded; persist history/attendance without blocking entry.
                                        mDatabase.updateChildren(attendanceUpdates);
                                    hasJoinedSession = true;
                                    mDatabase.child("sessions").child(currentRoomCode).child("participants").child(currentUser.getUid()).onDisconnect().removeValue();
                                    btnRaiseHand.setEnabled(true);
                                    launchUnity(currentUser);
                                } else {
                                    Toast.makeText(StudentHomeActivity.this,
                                            R.string.error_join_failed, Toast.LENGTH_SHORT).show();
                                }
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
        String uid = currentUser.getUid();
        mDatabase.child("users").child(uid).child("avatarId").get().addOnSuccessListener(snapshot -> {
            String avatarId = snapshot.getValue(String.class);
            if (TextUtils.isEmpty(avatarId)) avatarId = "Avatar Alpha";
            requestTokenAndLaunchUnity(uid, avatarId);
        }).addOnFailureListener(e -> requestTokenAndLaunchUnity(uid, "Avatar Alpha"));
    }

    private void requestTokenAndLaunchUnity(String uid, String avatarId) {
        btnEnterVrClassroom.setEnabled(false);
        btnEnterVrClassroom.setText(R.string.preparing_vr_classroom);
        UnityTokenProvider.requestToken(new UnityTokenProvider.Callback() {
            @Override
            public void onSuccess(@NonNull String customToken) {
                btnEnterVrClassroom.setEnabled(true);
                btnEnterVrClassroom.setText(R.string.btn_enter_vr_classroom);
                Intent launchIntent = UnityBridge.createLaunchIntent(
                        StudentHomeActivity.this, currentRoomCode, uid, false,
                        currentTeacherName, avatarId, customToken);
                if (launchIntent != null) {
                    try {
                        startActivity(launchIntent);
                    } catch (android.content.ActivityNotFoundException | SecurityException launchError) {
                        Toast.makeText(StudentHomeActivity.this, R.string.error_unity_app_not_installed, Toast.LENGTH_LONG).show();
                    }
                } else {
                    Toast.makeText(StudentHomeActivity.this,
                            R.string.error_unity_app_not_installed, Toast.LENGTH_LONG).show();
                }
            }

            @Override
            public void onFailure(@NonNull Exception error) {
                btnEnterVrClassroom.setEnabled(true);
                btnEnterVrClassroom.setText(R.string.btn_enter_vr_classroom);
                Toast.makeText(StudentHomeActivity.this,
                        R.string.unity_token_failed, Toast.LENGTH_LONG).show();
            }
        });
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
            // Mark as left instead of removing, so history is preserved
            Map<String, Object> leaveUpdate = new HashMap<>();
            leaveUpdate.put("leftAt", System.currentTimeMillis());
            mDatabase.child("sessions").child(currentRoomCode).child("participants")
                    .child(currentUser.getUid()).updateChildren(leaveUpdate);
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
        tvMuteStatus.setText(R.string.session_status_unmuted);
        btnToggleMic.setVisibility(View.GONE);
        btnToggleMic.setEnabled(false);
        btnToggleMic.setText(R.string.btn_mute_my_mic);
        tvStudentSessionDetails.setVisibility(View.GONE);
        if (llParticipantsContainer != null) llParticipantsContainer.setVisibility(View.GONE);
        llStudentParticipants.removeAllViews();
        btnEnterVrClassroom.setEnabled(false);
        btnLeaveClass.setVisibility(View.GONE);
        btnRaiseHand.setEnabled(false);
        btnRaiseHand.setText(R.string.btn_raise_hand);
        raiseHandContainer.setVisibility(View.GONE);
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
        long participantCount = countActiveParticipants(snapshot.child("participants"));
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
        if (llParticipantsContainer != null) llParticipantsContainer.setVisibility(View.VISIBLE);
        if (!participants.hasChildren()) {
            TextView empty = new TextView(this);
            empty.setText(R.string.participant_roster_empty);
            empty.setTextColor(getResources().getColor(R.color.text_hint));
            empty.setPadding(0, 8, 0, 8);
            llStudentParticipants.addView(empty);
            return;
        }

        for (DataSnapshot participant : participants.getChildren()) {
            // Skip participants who have left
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
        if (TextUtils.isEmpty(status)) return false;
        String normalized = status.trim().toLowerCase(java.util.Locale.US);
        return "active".equals(normalized) || "waiting".equals(normalized)
                || "live".equals(normalized) || "in_session".equals(normalized);
    }

    private boolean isLiveClassStatus(String status) {
        if (TextUtils.isEmpty(status)) return false;
        String normalized = status.trim().toLowerCase(java.util.Locale.US);
        // Generic "active" is not enough for a class card: it may describe
        // enrollment metadata without a currently running meeting.
        return "live".equals(normalized) || "in_session".equals(normalized);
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
                // Remove old card for this class if exists to prevent duplicates
                View old = llMyClasses.findViewWithTag(classId);
                if (old != null) llMyClasses.removeView(old);

                String name = snap.child("name").getValue(String.class);
                String status = snap.child("status").getValue(String.class);
                String teacherId = snap.child("teacherId").getValue(String.class);
                String sessionCode = snap.child("activeSessionCode").getValue(String.class);
                boolean isLive = isLiveClassStatus(status) && !TextUtils.isEmpty(sessionCode);

                View card = getLayoutInflater().inflate(R.layout.item_enrolled_class, llMyClasses, false);
                card.setTag(classId);
                TextView tvName = card.findViewById(R.id.tvClassName);
                TextView tvBadge = card.findViewById(R.id.tvClassStatusBadge);
                TextView tvTeacher = card.findViewById(R.id.tvTeacherName);
                TextView tvSubject = card.findViewById(R.id.tvClassSubject);
                TextView tvSchedule = card.findViewById(R.id.tvNextSchedule);
                TextView tvAnnouncement = card.findViewById(R.id.tvLatestAnnouncement);
                MaterialButton btnJoin = card.findViewById(R.id.btnJoinClass);
                
                // New UI elements
                View llClassDetails = card.findViewById(R.id.llClassDetails);
                androidx.recyclerview.widget.RecyclerView rvStudentList = card.findViewById(R.id.rvStudentList);
                
                // Set initial expanded state
                boolean expanded = classExpanded.getOrDefault(classId, false);
                llClassDetails.setVisibility(expanded ? View.VISIBLE : View.GONE);
                
                // Setup student list adapter
                StudentListAdapter adapter = new StudentListAdapter();
                rvStudentList.setLayoutManager(new androidx.recyclerview.widget.LinearLayoutManager(StudentHomeActivity.this));
                rvStudentList.setAdapter(adapter);
                rvStudentList.setVisibility(View.VISIBLE);
                
                // Toggle expansion
                View.OnClickListener toggleListener = v -> {
                    boolean currentlyExpanded = classExpanded.getOrDefault(classId, false);
                    classExpanded.put(classId, !currentlyExpanded);
                    llClassDetails.setVisibility(!currentlyExpanded ? View.VISIBLE : View.GONE);
                };
                tvName.setOnClickListener(toggleListener);
                card.setClickable(true);
                card.setFocusable(true);
                card.setOnClickListener(v -> {
                    if (isLive && !TextUtils.isEmpty(sessionCode)) joinFromClass(sessionCode);
                    else toggleListener.onClick(v);
                });

                tvName.setText(name != null ? name : classId);
                String subject = snap.child("subject").getValue(String.class);
                String schedule = snap.child("nextSession").getValue(String.class);
                String announcement = snap.child("announcement").getValue(String.class);
                tvSubject.setText(!TextUtils.isEmpty(subject) ? subject : "General class");
                tvSchedule.setText(!TextUtils.isEmpty(schedule)
                        ? getString(R.string.next_class_schedule, schedule)
                        : getString(R.string.no_schedule));
                tvAnnouncement.setText(!TextUtils.isEmpty(announcement)
                        ? getString(R.string.latest_announcement, announcement)
                        : getString(R.string.no_announcement));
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
                
                // Load enrolled students list with proper path and name resolution
                TextView tvNoStudents = card.findViewById(R.id.tvNoStudents);
                mDatabase.child("classes").child(classId).child("enrolledStudents")
                        .addListenerForSingleValueEvent(new ValueEventListener() {
                            @Override
                            public void onDataChange(@NonNull DataSnapshot dataSnapshot) {
                                if (!dataSnapshot.hasChildren()) {
                                    if (tvNoStudents != null) tvNoStudents.setVisibility(View.VISIBLE);
                                    rvStudentList.setVisibility(View.GONE);
                                    return;
                                }
                                
                                if (tvNoStudents != null) tvNoStudents.setVisibility(View.GONE);
                                rvStudentList.setVisibility(View.VISIBLE);
                                
                                List<String> names = new ArrayList<>();
                                long totalStudents = dataSnapshot.getChildrenCount();
                                
                                for (DataSnapshot studentSnap : dataSnapshot.getChildren()) {
                                    String studentUid = studentSnap.getKey();
                                    if (studentUid != null) {
                                        // Resolve UID to full name
                                        mDatabase.child("users").child(studentUid).child("fullName")
                                                .addListenerForSingleValueEvent(new ValueEventListener() {
                                                    @Override
                                                    public void onDataChange(@NonNull DataSnapshot nameSnap) {
                                                        String fullName = nameSnap.getValue(String.class);
                                                        names.add(fullName != null ? fullName : "Student");
                                                        // Update adapter once all names are loaded
                                                        if (names.size() == totalStudents) {
                                                            adapter.setStudents(names);
                                                        }
                                                    }
                                                    @Override
                                                    public void onCancelled(@NonNull DatabaseError e) {}
                                                });
                                    }
                                }
                            }
                            @Override
                            public void onCancelled(@NonNull DatabaseError databaseError) {}
                        });
                        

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
        if (!TextUtils.isEmpty(sessionCode)) {
            etRoomCode.setText(sessionCode);
            verifyRoomCode();
        }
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

    private static class StudentListAdapter extends androidx.recyclerview.widget.RecyclerView.Adapter<StudentListAdapter.ViewHolder> {
        private final List<String> studentNames = new ArrayList<>();

        public void setStudents(List<String> names) {
            studentNames.clear();
            studentNames.addAll(names);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull android.view.ViewGroup parent, int viewType) {
            TextView tv = new TextView(parent.getContext());
            tv.setLayoutParams(new android.view.ViewGroup.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
            tv.setPadding(0, 8, 0, 8);
            tv.setTextColor(parent.getContext().getResources().getColor(R.color.on_surface));
            tv.setTextSize(14f);
            return new ViewHolder(tv);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            holder.tvName.setText("• " + studentNames.get(position));
        }

        @Override
        public int getItemCount() {
            return studentNames.size();
        }

        static class ViewHolder extends androidx.recyclerview.widget.RecyclerView.ViewHolder {
            TextView tvName;
            ViewHolder(View itemView) {
                super(itemView);
                tvName = (TextView) itemView;
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser != null) {
            loadStudentProfile(currentUser.getUid());
        }
        String savedRoomCode = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getString(PREF_ROOM_CODE, "");
        if (TextUtils.isEmpty(savedRoomCode)) {
            currentRoomCode = null;
            hasJoinedSession = false;
            if (etRoomCode != null) {
                etRoomCode.setText("");
            }
        }
    }

    private long countActiveParticipants(DataSnapshot participants) {
        long count = 0;
        for (DataSnapshot participant : participants.getChildren()) {
            if (!participant.child("leftAt").exists()) count++;
        }
        return count;
    }
}
