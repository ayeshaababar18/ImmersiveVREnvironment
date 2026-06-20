package com.vrclassroom.app;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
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

import java.util.HashMap;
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
    private TextInputLayout tilRoomCode;
    private TextInputEditText etRoomCode;
    private MaterialButton btnVerifyCode;
    private MaterialButton btnEnterVrClassroom;
    private MaterialButton btnEditProfile;
    private MaterialButton btnRaiseHand;
    private MaterialButton btnLogout;
    private ProgressBar progressBar;

    private String currentRoomCode;
    private String currentTeacherName;
    private boolean isHandRaised;
    private boolean hasJoinedSession = false;  // Track if student has been added as participant
    private DatabaseReference currentSessionRef;
    private ValueEventListener sessionListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_student_home);

        mAuth = FirebaseAuth.getInstance();
        mDatabase = FirebaseDatabase.getInstance().getReference();

        initViews();
        setupClickListeners();
        loadWelcomeMessage();
        restorePreviousSessionIfActive();
    }

    private void initViews() {
        tvWelcome = findViewById(R.id.tvWelcome);
        tvConnectedLabel = findViewById(R.id.tvConnectedLabel);
        tvConnectedTeacher = findViewById(R.id.tvConnectedTeacher);
        tvMuteStatus = findViewById(R.id.tvMuteStatus);
        tilRoomCode = findViewById(R.id.tilRoomCode);
        etRoomCode = findViewById(R.id.etRoomCode);
        btnVerifyCode = findViewById(R.id.btnVerifyCode);
        btnEnterVrClassroom = findViewById(R.id.btnEnterVrClassroom);
        btnEditProfile = findViewById(R.id.btnEditProfile);
        btnRaiseHand = findViewById(R.id.btnRaiseHand);
        btnLogout = findViewById(R.id.btnTopLogout);
        progressBar = findViewById(R.id.progressBar);

        btnEnterVrClassroom.setEnabled(false);
        btnRaiseHand.setEnabled(false);
        btnVerifyCode.setEnabled(true);
        tvConnectedLabel.setVisibility(View.GONE);
        tvConnectedTeacher.setVisibility(View.GONE);
        tvMuteStatus.setVisibility(View.GONE);
    }

    private void setupClickListeners() {
        btnVerifyCode.setOnClickListener(v -> verifyRoomCode());
        btnEnterVrClassroom.setOnClickListener(v -> enterVrClassroom());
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
    }

    private void loadWelcomeMessage() {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser != null) {
            String displayName = currentUser.getDisplayName();
            String welcomeName = !TextUtils.isEmpty(displayName) ? displayName : currentUser.getEmail();
            tvWelcome.setText(getString(R.string.student_home_welcome) + "\n" + welcomeName);
        }
    }

    // =========================================================================
    // Room Code Verification
    // =========================================================================

    private void verifyRoomCode() {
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
                                        // Don't enable raise hand until student actually joins
                                        btnRaiseHand.setEnabled(false);
                                        rememberSession(roomCode);
                                        attachSessionListener(roomCode);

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
                participantData.put("isMuted", false);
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
                    participantData.put("isMuted", false);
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
                    clearVerifiedRoomUi();
                    Toast.makeText(StudentHomeActivity.this, R.string.error_room_expired, Toast.LENGTH_SHORT).show();
                    return;
                }
                Boolean muted = snapshot.child("isMuted").getValue(Boolean.class);
                tvMuteStatus.setText(Boolean.TRUE.equals(muted)
                        ? R.string.session_status_muted
                        : R.string.session_status_unmuted);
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
        btnEnterVrClassroom.setEnabled(false);
        btnRaiseHand.setEnabled(false);
        btnRaiseHand.setText(R.string.btn_raise_hand);
        clearStoredSession();
        detachSessionListener();
    }

    private boolean isSessionActive(String status) {
        return TextUtils.isEmpty(status) || "active".equals(status) || "waiting".equals(status);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        detachSessionListener();
    }
}
