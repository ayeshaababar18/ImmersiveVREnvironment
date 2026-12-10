package com.vrclassroom.app;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputFilter;
import android.text.TextUtils;
import android.view.View;
import android.widget.EditText;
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
import com.google.firebase.database.MutableData;
import com.google.firebase.database.Transaction;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class StudentHomeActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "vr_classroom_session";
    private static final String PREF_ROOM_CODE = "last_room_code";
    private static final long KICK_COOLDOWN_MS = 300000L;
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
    private View btnEnterVrClassroom; // hidden stub - button removed from layout
    private MaterialButton btnLeaveClass;
    private MaterialButton btnToggleMic;
    private MaterialButton btnEditProfile;
    private MaterialButton btnRaiseHand;
    private View raiseHandContainer;
    private MaterialButton btnLogout;
    private ProgressBar progressBar;

    private LinearLayout navHome;
    private LinearLayout navClasses;
    private LinearLayout navProfile;
    private LinearLayout navLogout;

    private View layoutHomeSection;
    private View layoutClassesSection;
    private View cardQuickSwitchClasses;
    private TextView tvClassesSummary;
    private ImageView ivNavHome;
    private ImageView ivNavClasses;
    private ImageView ivNavProfile;
    private TextView tvNavHome;
    private TextView tvNavClasses;
    private TextView tvNavProfile;
    private MaterialButton btnTabHome;
    private MaterialButton btnTabClasses;
    private boolean isCurrentTabHome = true;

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
    private DatabaseReference rejoinRequestRef;
    private ValueEventListener rejoinRequestListener;
    private AlertDialog rejoinWaitingDialog;

    // Class enrollment fields
    private LinearLayout llMyClasses;
    private TextView tvNoEnrolledClasses;
    private final List<DatabaseReference> classRefs = new ArrayList<>();
    private final List<ValueEventListener> classListeners = new ArrayList<>();
    private final Map<String, String> lastClassStatuses = new HashMap<>();
    private final Map<String, String> lastClassAnnouncements = new HashMap<>();
    private final Set<String> knownEnrolledClassIds = new HashSet<>();
    private boolean enrollmentsInitialLoaded = false;
    private final Map<String, Boolean> classExpanded = new HashMap<>();
    private ValueEventListener enrollmentListener;
    private DatabaseReference enrollmentRef;

    private static class EnrolledClassItem {
        String classId;
        String name;
        boolean isLive;
        String attachedSessionCode;
        View cardView;
        // Last activity time of the attached session and a callback that flips the card to idle.
        // A session listener does not fire when the heartbeat simply stops, so a timer uses these.
        long sessionLastActiveAt;
        Runnable applyIdle;
    }
    private final Handler staleCheckHandler = new Handler(Looper.getMainLooper());
    private final Runnable staleCheckRunnable = new Runnable() {
        @Override
        public void run() {
            long now = System.currentTimeMillis();
            for (EnrolledClassItem item : enrolledClassMap.values()) {
                if (item.isLive && item.applyIdle != null
                        && SessionLiveness.isStale(item.sessionLastActiveAt, now)) {
                    item.applyIdle.run();
                }
            }
            staleCheckHandler.postDelayed(this, STALE_CHECK_INTERVAL_MS);
        }
    };
    private static final long STALE_CHECK_INTERVAL_MS = 30_000L;
    private final Map<String, EnrolledClassItem> enrolledClassMap = new HashMap<>();
    private final Map<String, DatabaseReference> classSessionRefs = new HashMap<>();
    private final Map<String, ValueEventListener> classSessionListeners = new HashMap<>();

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
        // 9.3, 9.4: uppercase ASCII letters, at most 6 characters. setFilters replaces the filter that
        // android:maxLength creates, so the length filter is added explicitly.
        etRoomCode.setFilters(new InputFilter[] {
                new JoinCodeInputFilter(), new InputFilter.LengthFilter(JoinCodeValidator.LENGTH) });
        setupClickListeners();
        loadWelcomeMessage();
        ClassroomNotificationHelper.ensureChannel(this);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1002);
        }
        ClassroomNotificationService.start(this);
        loadEnrolledClasses();
        restorePreviousSessionIfActive();
        handleInviteIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleInviteIntent(intent);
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
        navClasses = findViewById(R.id.navClasses);
        navProfile = findViewById(R.id.navProfile);
        navLogout = findViewById(R.id.navLogout);
        layoutHomeSection = findViewById(R.id.layoutHomeSection);
        layoutClassesSection = findViewById(R.id.layoutClassesSection);
        cardQuickSwitchClasses = findViewById(R.id.cardQuickSwitchClasses);
        tvClassesSummary = findViewById(R.id.tvClassesSummary);
        ivNavHome = findViewById(R.id.ivNavHome);
        ivNavClasses = findViewById(R.id.ivNavClasses);
        ivNavProfile = findViewById(R.id.ivNavProfile);
        tvNavHome = findViewById(R.id.tvNavHome);
        tvNavClasses = findViewById(R.id.tvNavClasses);
        tvNavProfile = findViewById(R.id.tvNavProfile);
        btnTabHome = findViewById(R.id.btnTabHome);
        btnTabClasses = findViewById(R.id.btnTabClasses);
        llMyClasses = findViewById(R.id.llMyClasses);
        tvNoEnrolledClasses = findViewById(R.id.tvNoEnrolledClasses);

                if (btnEnterVrClassroom != null) btnEnterVrClassroom.setEnabled(false);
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
        // btnEnterVrClassroom removed from layout
        btnLeaveClass.setOnClickListener(v -> confirmLeaveCurrentRoom());
        btnToggleMic.setOnClickListener(v -> toggleStudentMic());
        btnRaiseHand.setOnClickListener(v -> toggleRaiseHand());
        btnEditProfile.setOnClickListener(v -> startActivity(new Intent(StudentHomeActivity.this, ProfileEditActivity.class)));
        btnLogout.setOnClickListener(v -> {
            leaveCurrentRoom();
            ClassroomNotificationService.stop(this);
            mAuth.signOut();
            Intent intent = new Intent(StudentHomeActivity.this, LoginActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
        });

        if (navHome != null) {
            navHome.setOnClickListener(v -> switchStudentTab(true));
        }
        if (navClasses != null) {
            navClasses.setOnClickListener(v -> switchStudentTab(false));
        }
        if (btnTabHome != null) {
            btnTabHome.setOnClickListener(v -> switchStudentTab(true));
        }
        if (btnTabClasses != null) {
            btnTabClasses.setOnClickListener(v -> switchStudentTab(false));
        }
        MaterialButton btnJoinClassWithCode = findViewById(R.id.btnJoinClassWithCode);
        if (btnJoinClassWithCode != null) {
            btnJoinClassWithCode.setOnClickListener(v -> showJoinClassDialog());
        }
        if (cardQuickSwitchClasses != null) {
            cardQuickSwitchClasses.setOnClickListener(v -> switchStudentTab(false));
        }
        if (navProfile != null) {
            navProfile.setOnClickListener(v -> startActivity(new Intent(StudentHomeActivity.this, ProfileEditActivity.class)));
        }
        if (navLogout != null) {
            navLogout.setOnClickListener(v -> {
                leaveCurrentRoom();
                ClassroomNotificationService.stop(this);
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
        tilRoomCode.setError(null);

        // 9.5, 9.9 to 9.12: validate before any database call. On failure the typed text is kept and
        // the field gets focus back. Only the canonical code (r.code) is used from here on.
        JoinCodeValidator.Result r = JoinCodeValidator.validate(
                etRoomCode.getText() != null ? etRoomCode.getText().toString() : "");
        if (!r.ok) {
            String message = getString(JoinCodeValidator.messageResId(r.reason));
            tilRoomCode.setError(message);
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
            etRoomCode.requestFocus();
            return;
        }
        final String roomCode = r.code;

        if (!NetworkUtils.isOnline(this)) {
            Toast.makeText(this, R.string.error_offline, Toast.LENGTH_SHORT).show();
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

                        String status = snapshot.child("status").getValue(String.class);
                        if (!isSessionActive(status)
                                || SessionLiveness.isStale(snapshot, System.currentTimeMillis())) {
                            showLoading(false);
                            clearVerifiedRoomUi();
                            Toast.makeText(StudentHomeActivity.this, R.string.error_room_expired, Toast.LENGTH_SHORT).show();
                            return;
                        }

                        FirebaseUser currentUser = mAuth.getCurrentUser();
                        boolean needsTeacherRejoinPermission = false;
                        if (currentUser != null) {
                            DataSnapshot participant = snapshot.child("participants").child(currentUser.getUid());
                            Boolean kicked = participant.child("kicked").getValue(Boolean.class);
                            if (Boolean.TRUE.equals(kicked)) {
                                Long kickedAt = participant.child("kickedAt").getValue(Long.class);
                                Long leftAt = participant.child("leftAt").getValue(Long.class);
                                Long effectiveKickedAt = kickedAt != null ? kickedAt : leftAt;
                                if (effectiveKickedAt != null && System.currentTimeMillis() - effectiveKickedAt < KICK_COOLDOWN_MS) {
                                    showLoading(false);
                                    clearVerifiedRoomUi();
                                    Toast.makeText(StudentHomeActivity.this, "You were temporarily removed from this class.", Toast.LENGTH_LONG).show();
                                    return;
                                }
                                String rejoinStatus = participant.child("rejoinStatus").getValue(String.class);
                                if (!"approved".equals(rejoinStatus)) {
                                    needsTeacherRejoinPermission = true;
                                }
                            }
                        }

                        long participantCount = countActiveParticipants(snapshot.child("participants"));
                        Integer maxParticipants = snapshot.child("maxParticipants").getValue(Integer.class);
                        int max = maxParticipants != null ? maxParticipants : DEFAULT_MAX_PARTICIPANTS;
                        boolean alreadyJoined = currentUser != null
                                && snapshot.child("participants").child(currentUser.getUid()).exists();
                        if (!alreadyJoined && participantCount >= max) {
                            showLoading(false);
                            clearVerifiedRoomUi();
                            Toast.makeText(StudentHomeActivity.this, R.string.error_room_full, Toast.LENGTH_SHORT).show();
                            return;
                        }

                        String rawTeacherId = snapshot.child("teacherId").getValue(String.class);
                        if (TextUtils.isEmpty(rawTeacherId)) {
                            rawTeacherId = snapshot.child("teacherUid").getValue(String.class);
                        }
                        final String teacherId = rawTeacherId;
                        if (TextUtils.isEmpty(teacherId)) {
                            showLoading(false);
                            Toast.makeText(StudentHomeActivity.this, R.string.error_join_failed, Toast.LENGTH_SHORT).show();
                            return;
                        }

                        String classId = snapshot.child("classId").getValue(String.class);
                        if (!TextUtils.isEmpty(classId) && currentUser == null) {
                            showLoading(false);
                            Toast.makeText(StudentHomeActivity.this,
                                    R.string.error_not_authenticated, Toast.LENGTH_SHORT).show();
                            return;
                        }
                        final boolean askRejoinPermission = needsTeacherRejoinPermission;
                        EnrollmentGate.check(classId,
                                currentUser != null ? currentUser.getUid() : null,
                                new EnrollmentGate.Callback() {
                                    @Override
                                    public void onResult(boolean allowed) {
                                        if (!allowed) {
                                            showLoading(false);
                                            clearVerifiedRoomUi();
                                            Toast.makeText(StudentHomeActivity.this,
                                                    R.string.error_class_access_denied,
                                                    Toast.LENGTH_LONG).show();
                                            return;
                                        }
                                        if (askRejoinPermission && currentUser != null) {
                                            requestRejoinPermission(roomCode, teacherId, currentUser);
                                        } else {
                                            continueVerifiedSession(roomCode, teacherId);
                                        }
                                    }

                                    @Override
                                    public void onError(@NonNull Exception error) {
                                        showLoading(false);
                                        Toast.makeText(StudentHomeActivity.this,
                                                R.string.error_db, Toast.LENGTH_SHORT).show();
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

    private void detachRejoinListener() {
        if (rejoinRequestRef != null && rejoinRequestListener != null) {
            rejoinRequestRef.removeEventListener(rejoinRequestListener);
        }
        rejoinRequestRef = null;
        rejoinRequestListener = null;
        if (rejoinWaitingDialog != null && rejoinWaitingDialog.isShowing()) {
            rejoinWaitingDialog.dismiss();
        }
        rejoinWaitingDialog = null;
    }

    private void requestRejoinPermission(String roomCode, String teacherId, FirebaseUser currentUser) {
        detachRejoinListener();
        final String uid = currentUser.getUid();
        mDatabase.child("users").child(uid).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot userSnapshot) {
                String name = userSnapshot.exists() ? userSnapshot.child("fullName").getValue(String.class) : null;
                if (TextUtils.isEmpty(name)) name = currentUser.getDisplayName();
                if (TextUtils.isEmpty(name)) name = currentUser.getEmail();
                if (TextUtils.isEmpty(name)) name = "Student";

                Map<String, Object> req = new HashMap<>();
                req.put("displayName", name);
                req.put("rejoinStatus", "pending");
                req.put("rejoinRequestedAt", System.currentTimeMillis());

                DatabaseReference partRef = mDatabase.child("sessions").child(roomCode).child("participants").child(uid);
                partRef.updateChildren(req).addOnCompleteListener(task -> {
                    showLoading(false);
                    if (!task.isSuccessful()) {
                        Toast.makeText(StudentHomeActivity.this, R.string.error_join_failed, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (isFinishing() || isDestroyed()) return;

                    rejoinWaitingDialog = new AlertDialog.Builder(StudentHomeActivity.this)
                            .setTitle("Permission Required")
                            .setMessage("You were previously removed from this class. Waiting for the teacher to allow you to rejoin...")
                            .setCancelable(false)
                            .setNegativeButton("Cancel", (d, w) -> {
                                detachRejoinListener();
                                partRef.child("rejoinStatus").setValue(null);
                                clearVerifiedRoomUi();
                            })
                            .show();

                    rejoinRequestRef = partRef;
                    rejoinRequestListener = new ValueEventListener() {
                        @Override
                        public void onDataChange(@NonNull DataSnapshot snap) {
                            Boolean kickedNow = snap.child("kicked").getValue(Boolean.class);
                            String statusNow = snap.child("rejoinStatus").getValue(String.class);
                            if (!Boolean.TRUE.equals(kickedNow) || "approved".equals(statusNow)) {
                                detachRejoinListener();
                                Toast.makeText(StudentHomeActivity.this, "Teacher allowed you to rejoin!", Toast.LENGTH_SHORT).show();
                                showLoading(true);
                                continueVerifiedSession(roomCode, teacherId);
                            } else if ("denied".equals(statusNow)) {
                                detachRejoinListener();
                                clearVerifiedRoomUi();
                                Toast.makeText(StudentHomeActivity.this, "Teacher does not allow you to join this class.", Toast.LENGTH_LONG).show();
                                if (!isFinishing() && !isDestroyed()) {
                                    new AlertDialog.Builder(StudentHomeActivity.this)
                                            .setTitle("Access Denied")
                                            .setMessage("Teacher does not allow you to join this class.")
                                            .setPositiveButton("OK", null)
                                            .show();
                                }
                            }
                        }

                        @Override
                        public void onCancelled(@NonNull DatabaseError error) {
                            detachRejoinListener();
                            Toast.makeText(StudentHomeActivity.this, R.string.error_db, Toast.LENGTH_SHORT).show();
                        }
                    };
                    partRef.addValueEventListener(rejoinRequestListener);
                });
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                showLoading(false);
                Toast.makeText(StudentHomeActivity.this, R.string.error_db, Toast.LENGTH_SHORT).show();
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

                final String joinName = name;
                // 4.10: read the existing node and the session mute flag first, so a rejoin keeps the lock.
                loadJoinLockFields(roomCode, currentUser.getUid(), new JoinLockCallback() {
                    @Override
                    public void onReady(@NonNull Map<String, Object> lockFields) {
                Map<String, Object> participantData = new HashMap<>();
                participantData.put("displayName", joinName);
                participantData.put("avatarId", userSnapshot.child("avatarId").getValue(String.class));
                participantData.put("avatarUrl", userSnapshot.child("avatarUrl").getValue(String.class));
                participantData.put("studentMuted", false);
                participantData.putAll(lockFields); // isMuted, mutedByTeacher, raisedHand, raisedHandAt, inVR
                participantData.put("lastSeenAt", System.currentTimeMillis());
                participantData.put("joinedAt", System.currentTimeMillis());
                participantData.put("status", "active");
                participantData.put("leftAt", null);
                participantData.put("lastSeen", com.google.firebase.database.ServerValue.TIMESTAMP);
                isHandRaised = false;

                // Record the active participant and permanent attendance in one
                // atomic write. Leaving only changes the active participant node.
                writeParticipantNode(roomCode, currentUser.getUid(), participantData)
                        .addOnCompleteListener(task -> {
                            showLoading(false);
                            if (task.isSuccessful()) {
                                    // Admission succeeded; persist history/attendance without blocking entry.
                                    mDatabase.child("sessions").child(roomCode).child("participantHistory").child(currentUser.getUid()).setValue(participantData);
                                    mDatabase.child("attendance").child(roomCode).child(currentUser.getUid()).setValue(participantData);
                                hasJoinedSession = true;
                                Map<String, Object> disconnectUpdates = new HashMap<>();
                                disconnectUpdates.put("status", "left");
                                disconnectUpdates.put("leftAt", com.google.firebase.database.ServerValue.TIMESTAMP);
                                mDatabase.child("sessions").child(roomCode).child("participants").child(currentUser.getUid()).onDisconnect().updateChildren(disconnectUpdates);
                                mDatabase.child("attendance").child(roomCode).child(currentUser.getUid()).onDisconnect().updateChildren(disconnectUpdates);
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
                    public void onFailure() {
                        showLoading(false);
                        Toast.makeText(StudentHomeActivity.this, R.string.error_join_failed, Toast.LENGTH_SHORT).show();
                    }
                });
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) { }
        });
    }

    /** Receives the lock and presence fields a join must write (see MuteLock.initialFor). */
    private interface JoinLockCallback {
        void onReady(@NonNull Map<String, Object> lockFields);
        void onFailure();
    }

    /**
     * 4.10: reads the participant node and the session mute flag, then hands back the
     * lock and presence fields. A failed read aborts the join, because writing without
     * knowing the lock could clear it.
     */
    private void loadJoinLockFields(String roomCode, String uid, JoinLockCallback callback) {
        DatabaseReference sessionRef = mDatabase.child("sessions").child(roomCode);
        sessionRef.child("participants").child(uid).get().addOnCompleteListener(nodeTask -> {
            if (!nodeTask.isSuccessful()) {
                callback.onFailure();
                return;
            }
            DataSnapshot existing = nodeTask.getResult();
            sessionRef.child("isMuted").get().addOnCompleteListener(flagTask -> {
                if (!flagTask.isSuccessful()) {
                    callback.onFailure();
                    return;
                }
                Boolean sessionMuted = flagTask.getResult().getValue(Boolean.class);
                callback.onReady(MuteLock.initialFor(existing, sessionMuted));
            });
        });
    }

    /**
     * Merges the join data into the participant node. Fields the join does not own are
     * kept; the kick marker is cleared because the join gate already honoured it.
     */
    private com.google.android.gms.tasks.Task<Void> writeParticipantNode(String roomCode, String uid,
                                                                       Map<String, Object> participantData) {
        Map<String, Object> merge = new HashMap<>(participantData);
        merge.put("kicked", null);
        merge.put("kickedAt", null);
        merge.put("rejoinStatus", null);
        merge.put("rejoinRequestedAt", null);
        return mDatabase.child("sessions").child(roomCode).child("participants").child(uid).updateChildren(merge);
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

                    final String joinName = name;
                    final String joinRoomCode = currentRoomCode;
                    // 4.10: same rule as autoJoinAsParticipant; a rejoin keeps the lock.
                    loadJoinLockFields(joinRoomCode, currentUser.getUid(), new JoinLockCallback() {
                        @Override
                        public void onReady(@NonNull Map<String, Object> lockFields) {
                    Map<String, Object> participantData = new HashMap<>();
                    participantData.put("displayName", joinName);
                    participantData.put("avatarId", userSnapshot.child("avatarId").getValue(String.class));
                    participantData.put("avatarUrl", userSnapshot.child("avatarUrl").getValue(String.class));
                    participantData.put("studentMuted", false);
                    participantData.putAll(lockFields); // isMuted, mutedByTeacher, raisedHand, raisedHandAt, inVR
                    participantData.put("lastSeenAt", System.currentTimeMillis());
                    participantData.put("joinedAt", System.currentTimeMillis());
                    participantData.put("status", "active");
                    participantData.put("leftAt", null);
                    participantData.put("lastSeen", com.google.firebase.database.ServerValue.TIMESTAMP);
                    isHandRaised = false;

                    writeParticipantNode(joinRoomCode, currentUser.getUid(), participantData)
                            .addOnCompleteListener(task -> {
                                if (task.isSuccessful()) {
                                        // Admission succeeded; persist history/attendance without blocking entry.
                                        mDatabase.child("sessions").child(currentRoomCode).child("participantHistory").child(currentUser.getUid()).setValue(participantData);
                                        mDatabase.child("attendance").child(currentRoomCode).child(currentUser.getUid()).setValue(participantData);
                                    hasJoinedSession = true;
                                    Map<String, Object> disconnectUpdates2 = new HashMap<>();
                                    disconnectUpdates2.put("status", "left");
                                    disconnectUpdates2.put("leftAt", com.google.firebase.database.ServerValue.TIMESTAMP);
                                    mDatabase.child("sessions").child(currentRoomCode).child("participants").child(currentUser.getUid()).onDisconnect().updateChildren(disconnectUpdates2);
                                    mDatabase.child("attendance").child(currentRoomCode).child(currentUser.getUid()).onDisconnect().updateChildren(disconnectUpdates2);
                                    btnRaiseHand.setEnabled(true);
                                    launchUnity(currentUser);
                                } else {
                                    Toast.makeText(StudentHomeActivity.this,
                                            R.string.error_join_failed, Toast.LENGTH_SHORT).show();
                                }
                            });
                        }

                        @Override
                        public void onFailure() {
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
                Intent launchIntent = new Intent(StudentHomeActivity.this, StudentSessionActivity.class);
        launchIntent.putExtra("roomCode", currentRoomCode);
        launchIntent.putExtra("teacherName", currentTeacherName);
        startActivity(launchIntent);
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
        if (btnEnterVrClassroom != null) btnEnterVrClassroom.setEnabled(false);
        btnRaiseHand.setEnabled(false);
        // 5.1, 5.2: raisedHand and raisedHandAt are written together in one update.
        Map<String, Object> handUpdate = new HashMap<>();
        handUpdate.put("raisedHand", isHandRaised);
        handUpdate.put("raisedHandAt", isHandRaised ? com.google.firebase.database.ServerValue.TIMESTAMP : null);
        mDatabase.child("sessions").child(currentRoomCode).child("participants")
                .child(currentUser.getUid())
                .updateChildren(handUpdate)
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
        // A stored value that is not a valid join code (for example from an older version) is dropped
        // without an error, because the student did not type it.
        JoinCodeValidator.Result stored = JoinCodeValidator.validate(roomCode);
        if (!stored.ok) {
            clearStoredSession();
            return;
        }
        etRoomCode.setText(stored.code);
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
            leaveUpdate.put("status", "left");
            leaveUpdate.put("leftAt", System.currentTimeMillis());
            mDatabase.child("sessions").child(currentRoomCode).child("participants")
                    .child(currentUser.getUid()).updateChildren(leaveUpdate);
            mDatabase.child("attendance").child(currentRoomCode)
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
                btnLeaveClass.setVisibility(View.GONE);
        if (btnEnterVrClassroom != null) btnEnterVrClassroom.setEnabled(false);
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

                // Profiles saved before universityIdKey existed have only universityId.
                // Add the lowercase lookup key so the teacher can enroll by student ID.
                String universityId = snapshot.child("universityId").getValue(String.class);
                String universityIdKey = snapshot.child("universityIdKey").getValue(String.class);
                if (!TextUtils.isEmpty(universityId) && !universityId.trim().isEmpty()
                        && TextUtils.isEmpty(universityIdKey)) {
                    Object key = StudentIdentifier.profileFields(universityId).get("universityIdKey");
                    mDatabase.child("users").child(uid).child("universityIdKey").setValue(key);
                }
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
        staleCheckHandler.removeCallbacks(staleCheckRunnable);
        detachRejoinListener();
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
                    enrollmentsInitialLoaded = true;
                    return;
                }
                tvNoEnrolledClasses.setVisibility(View.GONE);
                for (DataSnapshot entry : snapshot.getChildren()) {
                    String classId = entry.getKey();
                    if (!TextUtils.isEmpty(classId)) {
                        if (enrollmentsInitialLoaded && !knownEnrolledClassIds.contains(classId)) {
                            notifyNewEnrollment(classId);
                        }
                        knownEnrolledClassIds.add(classId);
                        attachClassListener(classId);
                    }
                }
                enrollmentsInitialLoaded = true;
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
                    detachSessionListenerForClass(classId);
                    enrolledClassMap.remove(classId);
                    lastClassStatuses.remove(classId);
                    refreshClassListOrder();
                    return;
                }

                String name = snap.child("name").exists() ? snap.child("name").getValue(String.class) : snap.child("title").getValue(String.class);
                String rawStatus = snap.child("status").getValue(String.class);
                String teacherId = snap.child("teacherId").getValue(String.class);
                String sessionCode = snap.child("activeSessionCode").getValue(String.class);
                if (TextUtils.isEmpty(sessionCode)) {
                    sessionCode = snap.child("roomCode").getValue(String.class);
                }

                EnrolledClassItem item = enrolledClassMap.get(classId);
                View card;
                boolean isNewCard = false;
                if (item != null && item.cardView != null) {
                    card = item.cardView;
                } else {
                    isNewCard = true;
                    card = getLayoutInflater().inflate(R.layout.item_enrolled_class, llMyClasses, false);
                    card.setTag(classId);
                    item = new EnrolledClassItem();
                    item.classId = classId;
                    item.cardView = card;
                    enrolledClassMap.put(classId, item);
                }
                item.name = name != null ? name : classId;

                TextView tvName = card.findViewById(R.id.tvClassName);
                TextView tvBadge = card.findViewById(R.id.tvClassStatusBadge);
                TextView tvTeacher = card.findViewById(R.id.tvTeacherName);
                TextView tvSubject = card.findViewById(R.id.tvClassSubject);
                TextView tvSchedule = card.findViewById(R.id.tvNextSchedule);
                TextView tvAnnouncement = card.findViewById(R.id.tvLatestAnnouncement);
                MaterialButton btnJoin = card.findViewById(R.id.btnJoinClass);
                MaterialButton btnChat = card.findViewById(R.id.btnClassChat);
                if (btnChat != null) {
                    btnChat.setOnClickListener(v -> {
                        Intent chatIntent = new Intent(StudentHomeActivity.this, ClassChatActivity.class);
                        chatIntent.putExtra(ClassChatActivity.EXTRA_CLASS_ID, classId);
                        chatIntent.putExtra(ClassChatActivity.EXTRA_CLASS_NAME,
                                name != null ? name : "Class Chat");
                        startActivity(chatIntent);
                    });
                }

                // Setup details & expansion toggle
                View llClassDetails = card.findViewById(R.id.llClassDetails);
                androidx.recyclerview.widget.RecyclerView rvStudentList = card.findViewById(R.id.rvStudentList);

                boolean expanded = classExpanded.getOrDefault(classId, false);
                llClassDetails.setVisibility(expanded ? View.VISIBLE : View.GONE);

                if (isNewCard) {
                    StudentListAdapter adapter = new StudentListAdapter();
                    rvStudentList.setLayoutManager(new androidx.recyclerview.widget.LinearLayoutManager(StudentHomeActivity.this));
                    rvStudentList.setAdapter(adapter);
                    rvStudentList.setVisibility(View.VISIBLE);
                    loadEnrolledStudents(classId, card, rvStudentList, adapter);
                }

                TextView tvToggle = card.findViewById(R.id.tvToggleClassmates);
                View.OnClickListener toggleListener = v -> {
                    boolean currentlyExpanded = classExpanded.getOrDefault(classId, false);
                    classExpanded.put(classId, !currentlyExpanded);
                    llClassDetails.setVisibility(!currentlyExpanded ? View.VISIBLE : View.GONE);
                    if (tvToggle != null) {
                        tvToggle.setText(!currentlyExpanded ? "👥 Hide Classmates ▲" : "👥 View Classmates ▼");
                    }
                };
                tvName.setOnClickListener(toggleListener);
                if (tvToggle != null) {
                    tvToggle.setOnClickListener(toggleListener);
                    tvToggle.setText(expanded ? "👥 Hide Classmates ▲" : "👥 View Classmates ▼");
                }

                tvName.setText(item.name);
                String subject = snap.child("subject").getValue(String.class);
                String schedule = snap.child("nextSession").getValue(String.class);
                String announcement = snap.child("announcement").getValue(String.class);
                if (TextUtils.isEmpty(announcement) && snap.hasChild("announcements")) {
                    long latestTime = 0;
                    for (DataSnapshot c : snap.child("announcements").getChildren()) {
                        String txt = c.child("text").getValue(String.class);
                        if (TextUtils.isEmpty(txt)) txt = c.child("message").getValue(String.class);
                        Long t = c.child("timestamp").getValue(Long.class);
                        if (t == null) t = c.child("createdAt").getValue(Long.class);
                        if (!TextUtils.isEmpty(txt)) {
                            if (t != null && t >= latestTime) {
                                latestTime = t;
                                announcement = txt;
                            } else if (announcement == null) {
                                announcement = txt;
                            }
                        }
                    }
                }

                tvSubject.setText(!TextUtils.isEmpty(subject) ? subject : "General class");
                tvSchedule.setText(!TextUtils.isEmpty(schedule)
                        ? getString(R.string.next_class_schedule, schedule)
                        : getString(R.string.no_schedule));
                if (!TextUtils.isEmpty(announcement)) {
                    tvAnnouncement.setText(announcement);
                    tvAnnouncement.setTextColor(getResources().getColor(R.color.on_surface));
                } else {
                    tvAnnouncement.setText(R.string.no_announcement);
                    tvAnnouncement.setTextColor(getResources().getColor(R.color.text_hint));
                }

                String prevAnnouncement = lastClassAnnouncements.get(classId);
                if (prevAnnouncement == null) {
                    lastClassAnnouncements.put(classId, announcement != null ? announcement : "");
                } else if (!TextUtils.isEmpty(announcement) && !announcement.equals(prevAnnouncement)) {
                    lastClassAnnouncements.put(classId, announcement);
                    String title = "📢 " + item.name + " Announcement";
                    Toast.makeText(StudentHomeActivity.this, title + ": " + announcement, Toast.LENGTH_LONG).show();
                }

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

                // Bind real-time active status with actual session verification
                bindClassActiveState(classId, item.name, rawStatus, sessionCode, item, card, tvBadge, btnJoin, toggleListener);
            }
            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        ref.addValueEventListener(listener);
        classRefs.add(ref);
        classListeners.add(listener);
    }

    private void loadEnrolledStudents(String classId, View card, androidx.recyclerview.widget.RecyclerView rvStudentList, StudentListAdapter adapter) {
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
                                mDatabase.child("users").child(studentUid).child("fullName")
                                        .addListenerForSingleValueEvent(new ValueEventListener() {
                                            @Override
                                            public void onDataChange(@NonNull DataSnapshot nameSnap) {
                                                String fullName = nameSnap.getValue(String.class);
                                                names.add(fullName != null ? fullName : "Student");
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
    }

    private void bindClassActiveState(String classId, String className, String rawStatus, String sessionCode,
                                      EnrolledClassItem item, View card, TextView tvBadge, MaterialButton btnJoin,
                                      View.OnClickListener toggleListener) {
        if (TextUtils.isEmpty(sessionCode)) {
            detachSessionListenerForClass(classId);
            item.attachedSessionCode = null;
            applyClassStatusUi(classId, className, false, null, item, card, tvBadge, btnJoin, toggleListener);
            return;
        }

        // If listener is already attached to this exact session code, do not re-attach!
        if (sessionCode.equals(item.attachedSessionCode) && classSessionRefs.containsKey(classId)) {
            return;
        }

        detachSessionListenerForClass(classId);
        item.attachedSessionCode = sessionCode;
        final String activeCode = sessionCode;
        DatabaseReference sRef = mDatabase.child("sessions").child(activeCode);
        ValueEventListener sListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot sSnap) {
                String sStatus = sSnap.child("status").getValue(String.class);
                boolean reallyLive = sSnap.exists() && isSessionActive(sStatus)
                        && !SessionLiveness.isStale(sSnap, System.currentTimeMillis());
                item.sessionLastActiveAt = sSnap.exists() ? SessionLiveness.lastActiveMillis(sSnap) : 0L;
                item.applyIdle = () -> applyClassStatusUi(classId, className, false, null, item, card, tvBadge, btnJoin, toggleListener);

                if (!reallyLive) {
                    applyClassStatusUi(classId, className, false, null, item, card, tvBadge, btnJoin, toggleListener);
                } else {
                    applyClassStatusUi(classId, className, true, activeCode, item, card, tvBadge, btnJoin, toggleListener);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                applyClassStatusUi(classId, className, false, null, item, card, tvBadge, btnJoin, toggleListener);
            }
        };

        classSessionRefs.put(classId, sRef);
        classSessionListeners.put(classId, sListener);
        sRef.addValueEventListener(sListener);
    }

    private void applyClassStatusUi(String classId, String className, boolean isLive, String sessionCode,
                                    EnrolledClassItem item, View card, TextView tvBadge, MaterialButton btnJoin,
                                    View.OnClickListener toggleListener) {
        item.isLive = isLive;

        if (isLive && !TextUtils.isEmpty(sessionCode)) {
            tvBadge.setText(R.string.status_in_session);
            tvBadge.setTextColor(getResources().getColor(R.color.color_live));
            btnJoin.setVisibility(View.VISIBLE);
            btnJoin.setOnClickListener(v -> joinFromClass(sessionCode));
            card.setClickable(true);
            card.setFocusable(true);
            card.setOnClickListener(v -> joinFromClass(sessionCode));

            String lastStatus = lastClassStatuses.get(classId);
            if (!"in_session".equals(lastStatus)) {
                String liveMsg = getString(R.string.notification_class_started_message, className != null ? className : "Class");
                Toast.makeText(StudentHomeActivity.this, liveMsg, Toast.LENGTH_LONG).show();
            }
            lastClassStatuses.put(classId, "in_session");
        } else {
            tvBadge.setText(R.string.status_idle);
            tvBadge.setTextColor(getResources().getColor(R.color.color_idle));
            btnJoin.setVisibility(View.GONE);
            card.setClickable(true);
            card.setFocusable(true);
            card.setOnClickListener(toggleListener);
            lastClassStatuses.put(classId, "idle");
        }

        refreshClassListOrder();
    }

    private synchronized void refreshClassListOrder() {
        if (llMyClasses == null) return;
        List<EnrolledClassItem> list = new ArrayList<>(enrolledClassMap.values());
        Collections.sort(list, (a, b) -> {
            if (a.isLive != b.isLive) {
                return a.isLive ? -1 : 1; // Live classes on top!
            }
            String nameA = a.name != null ? a.name : "";
            String nameB = b.name != null ? b.name : "";
            return nameA.compareToIgnoreCase(nameB);
        });

        if (tvClassesSummary != null) {
            int count = enrolledClassMap.size();
            tvClassesSummary.setText(count > 0 ? (count + " enrolled class" + (count > 1 ? "es" : "") + " • Tap to view") : "View all classes, schedules & announcements");
        }

        // Check if current child order already matches the sorted order
        if (llMyClasses.getChildCount() == list.size()) {
            boolean alreadySorted = true;
            for (int i = 0; i < list.size(); i++) {
                if (llMyClasses.getChildAt(i) != list.get(i).cardView) {
                    alreadySorted = false;
                    break;
                }
            }
            if (alreadySorted) {
                return; // Order already identical! ZERO removals, ZERO layout churn, ZERO blinking!
            }
        }

        llMyClasses.removeAllViews();
        for (EnrolledClassItem it : list) {
            if (it.cardView != null) {
                android.view.ViewParent parent = it.cardView.getParent();
                if (parent instanceof android.view.ViewGroup) {
                    ((android.view.ViewGroup) parent).removeView(it.cardView);
                }
                llMyClasses.addView(it.cardView);
            }
        }
    }

    private void detachSessionListenerForClass(String classId) {
        DatabaseReference sRef = classSessionRefs.remove(classId);
        ValueEventListener sListener = classSessionListeners.remove(classId);
        if (sRef != null && sListener != null) {
            sRef.removeEventListener(sListener);
        }
    }

    private void switchStudentTab(boolean isHome) {
        isCurrentTabHome = isHome;
        if (layoutHomeSection != null) layoutHomeSection.setVisibility(isHome ? View.VISIBLE : View.GONE);
        if (layoutClassesSection != null) layoutClassesSection.setVisibility(isHome ? View.GONE : View.VISIBLE);

        int activeColor = ContextCompat.getColor(this, R.color.primary);
        int inactiveColor = ContextCompat.getColor(this, R.color.text_hint);

        if (btnTabHome != null) {
            btnTabHome.setBackgroundTintList(ColorStateList.valueOf(isHome ? activeColor : Color.TRANSPARENT));
            btnTabHome.setTextColor(isHome ? Color.WHITE : inactiveColor);
            btnTabHome.setTypeface(null, isHome ? Typeface.BOLD : Typeface.NORMAL);
        }
        if (btnTabClasses != null) {
            btnTabClasses.setBackgroundTintList(ColorStateList.valueOf(!isHome ? activeColor : Color.TRANSPARENT));
            btnTabClasses.setTextColor(!isHome ? Color.WHITE : inactiveColor);
            btnTabClasses.setTypeface(null, !isHome ? Typeface.BOLD : Typeface.NORMAL);
        }

        if (ivNavHome != null) ivNavHome.setImageTintList(ColorStateList.valueOf(isHome ? activeColor : inactiveColor));
        if (tvNavHome != null) {
            tvNavHome.setTextColor(isHome ? activeColor : inactiveColor);
            tvNavHome.setTypeface(null, isHome ? Typeface.BOLD : Typeface.NORMAL);
        }

        if (ivNavClasses != null) ivNavClasses.setImageTintList(ColorStateList.valueOf(!isHome ? activeColor : inactiveColor));
        if (tvNavClasses != null) {
            tvNavClasses.setTextColor(!isHome ? activeColor : inactiveColor);
            tvNavClasses.setTypeface(null, !isHome ? Typeface.BOLD : Typeface.NORMAL);
        }
    }

    @Override
    public void onBackPressed() {
        if (!isCurrentTabHome) {
            switchStudentTab(true);
            return;
        }
        super.onBackPressed();
    }

    private void joinFromClass(String sessionCode) {
        if (!TextUtils.isEmpty(sessionCode)) {
            switchStudentTab(true);
            // The class record is not trusted: the length filter would cut a long value to 6
            // characters and could turn it into a different, valid code.
            JoinCodeValidator.Result r = JoinCodeValidator.validate(sessionCode);
            if (!r.ok) {
                Toast.makeText(this, JoinCodeValidator.messageResId(r.reason), Toast.LENGTH_SHORT).show();
                return;
            }
            etRoomCode.setText(r.code);
            verifyRoomCode();
        }
    }

    private void detachClassListeners() {
        for (int i = 0; i < classRefs.size(); i++) {
            classRefs.get(i).removeEventListener(classListeners.get(i));
        }
        classRefs.clear();
        classListeners.clear();

        for (Map.Entry<String, DatabaseReference> entry : classSessionRefs.entrySet()) {
            ValueEventListener l = classSessionListeners.get(entry.getKey());
            if (l != null) entry.getValue().removeEventListener(l);
        }
        classSessionRefs.clear();
        classSessionListeners.clear();
        enrolledClassMap.clear();
        lastClassStatuses.clear();
        if (llMyClasses != null) llMyClasses.removeAllViews();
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
    protected void onPause() {
        super.onPause();
        staleCheckHandler.removeCallbacks(staleCheckRunnable);
    }

    @Override
    protected void onResume() {
        super.onResume();
        staleCheckHandler.removeCallbacks(staleCheckRunnable);
        staleCheckHandler.postDelayed(staleCheckRunnable, STALE_CHECK_INTERVAL_MS);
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

    private void handleInviteIntent(Intent intent) {
        if (intent == null) return;
        String inviteCode = intent.getStringExtra("inviteCode");
        if (TextUtils.isEmpty(inviteCode) && intent.getData() != null) {
            inviteCode = intent.getData().getQueryParameter("code");
        }
        if (!TextUtils.isEmpty(inviteCode)) {
            intent.removeExtra("inviteCode");
            switchStudentTab(false);
            enrollInClassByCode(inviteCode, true);
        }
    }

    private void showJoinClassDialog() {
        final EditText input = new EditText(this);
        input.setHint(R.string.hint_enter_class_code);
        input.setFilters(new InputFilter[]{
                new JoinCodeInputFilter(), new InputFilter.LengthFilter(JoinCodeValidator.LENGTH)
        });
        input.setSingleLine(true);

        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, 0);
        container.addView(input);

        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_join_class_title)
                .setView(container)
                .setPositiveButton("Join", (d, w) -> {
                    String code = input.getText() != null ? input.getText().toString() : "";
                    enrollInClassByCode(code, false);
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void enrollInClassByCode(String rawCode, boolean confirmWithDialog) {
        FirebaseUser user = mAuth.getCurrentUser();
        if (user == null) return;
        JoinCodeValidator.Result r = JoinCodeValidator.validate(rawCode);
        if (!r.ok) {
            Toast.makeText(this, JoinCodeValidator.messageResId(r.reason), Toast.LENGTH_SHORT).show();
            return;
        }
        final String code = r.code;
        mDatabase.child("classes").orderByChild("roomCode").equalTo(code)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (!snapshot.exists() || !snapshot.hasChildren()) {
                            Toast.makeText(StudentHomeActivity.this,
                                    getString(R.string.join_class_not_found, code),
                                    Toast.LENGTH_LONG).show();
                            return;
                        }
                        DataSnapshot classSnap = snapshot.getChildren().iterator().next();
                        final String classId = classSnap.getKey();
                        if (TextUtils.isEmpty(classId)) return;
                        String className = classSnap.child("name").getValue(String.class);
                        if (TextUtils.isEmpty(className)) className = "Class";
                        final String finalClassName = className;

                        boolean alreadyInClass = classSnap.child("enrolledStudents").child(user.getUid()).exists();
                        mDatabase.child("enrollments").child(user.getUid()).child(classId)
                                .addListenerForSingleValueEvent(new ValueEventListener() {
                                    @Override
                                    public void onDataChange(@NonNull DataSnapshot enrollSnap) {
                                        if (alreadyInClass && enrollSnap.exists()) {
                                            Toast.makeText(StudentHomeActivity.this,
                                                    getString(R.string.join_class_already_enrolled, finalClassName),
                                                    Toast.LENGTH_SHORT).show();
                                            return;
                                        }
                                        if (confirmWithDialog) {
                                            String teacherName = classSnap.child("teacherName").getValue(String.class);
                                            String msg = "Join \"" + finalClassName + "\""
                                                    + (!TextUtils.isEmpty(teacherName) ? " by " + teacherName : "")
                                                    + "?";
                                            new AlertDialog.Builder(StudentHomeActivity.this)
                                                    .setTitle(R.string.dialog_join_class_title)
                                                    .setMessage(msg)
                                                    .setPositiveButton("Join", (d, w) -> performSelfEnrollment(user, classId, finalClassName))
                                                    .setNegativeButton(R.string.btn_cancel, null)
                                                    .show();
                                        } else {
                                            performSelfEnrollment(user, classId, finalClassName);
                                        }
                                    }

                                    @Override
                                    public void onCancelled(@NonNull DatabaseError error) {
                                        Toast.makeText(StudentHomeActivity.this,
                                                FirebaseErrorParser.getFriendlyErrorMessage(error.toException(), StudentHomeActivity.this),
                                                Toast.LENGTH_SHORT).show();
                                    }
                                });
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        Toast.makeText(StudentHomeActivity.this,
                                FirebaseErrorParser.getFriendlyErrorMessage(error.toException(), StudentHomeActivity.this),
                                Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void performSelfEnrollment(FirebaseUser user, String classId, String className) {
        final String displayName = !TextUtils.isEmpty(user.getDisplayName())
                ? user.getDisplayName()
                : (!TextUtils.isEmpty(user.getEmail()) ? user.getEmail() : "Student");
        mDatabase.child("classes").child(classId).child("enrolledStudents").child(user.getUid())
                .runTransaction(new Transaction.Handler() {
                    @NonNull
                    @Override
                    public Transaction.Result doTransaction(@NonNull MutableData currentData) {
                        if (currentData.getValue() != null) {
                            return Transaction.abort();
                        }
                        Map<String, Object> record = new HashMap<>();
                        record.put("enrolledAt", System.currentTimeMillis());
                        record.put("source", "invite_link");
                        record.put("name", displayName);
                        if (!TextUtils.isEmpty(user.getEmail())) {
                            record.put("email", user.getEmail());
                        }
                        currentData.setValue(record);
                        return Transaction.success(currentData);
                    }

                    @Override
                    public void onComplete(DatabaseError error, boolean committed, DataSnapshot currentData) {
                        if (error != null) {
                            Toast.makeText(StudentHomeActivity.this,
                                    FirebaseErrorParser.getFriendlyErrorMessage(error.toException(), StudentHomeActivity.this),
                                    Toast.LENGTH_LONG).show();
                            return;
                        }
                        mDatabase.child("enrollments").child(user.getUid()).child(classId).setValue(true)
                                .addOnSuccessListener(unused -> {
                                    Toast.makeText(StudentHomeActivity.this,
                                            committed
                                                    ? getString(R.string.join_class_success, className)
                                                    : getString(R.string.join_class_already_enrolled, className),
                                            Toast.LENGTH_SHORT).show();
                                })
                                .addOnFailureListener(e -> Toast.makeText(StudentHomeActivity.this,
                                        FirebaseErrorParser.getFriendlyErrorMessage(e, StudentHomeActivity.this),
                                        Toast.LENGTH_LONG).show());
                    }
                });
    }

    private void notifyNewEnrollment(String classId) {
        mDatabase.child("classes").child(classId).child("name")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        String className = snapshot.getValue(String.class);
                        if (TextUtils.isEmpty(className)) className = "a new class";
                        String msg = "You have been enrolled in " + className + ".";
                        Toast.makeText(StudentHomeActivity.this, msg, Toast.LENGTH_LONG).show();
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {}
                });
    }

    private long countActiveParticipants(DataSnapshot participants) {
        long count = 0;
        for (DataSnapshot participant : participants.getChildren()) {
            if (!participant.child("leftAt").exists()) count++;
        }
        return count;
    }
}
