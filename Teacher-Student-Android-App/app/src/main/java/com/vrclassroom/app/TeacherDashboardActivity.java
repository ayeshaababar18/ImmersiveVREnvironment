package com.vrclassroom.app;

// =============================================================================
// TeacherDashboardActivity.java — Teacher's Main Hub (Placeholder)
// =============================================================================
// Current functionality:
//   • Displays a welcome message with the teacher's email
//   • Provides a logout button
//
// Future tasks (Ismail) will add:
//   • Room Code Generator (6-digit code)
//   • "Mute All" button interface
//   • Android Intent bridge to launch the Unity VR app
//
// Part of: Identity Layer & Teacher Ecosystem (Ismail's tasks)
// =============================================================================

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

public class TeacherDashboardActivity extends AppCompatActivity {

    private static final int MAX_PARTICIPANTS = 30;
    private static final int ROOM_CODE_RETRY_LIMIT = 8;
    
    private static final String PREFS_NAME = "vr_classroom_teacher_session";
    private static final String PREF_ROOM_CODE = "last_room_code";

    // =========================================================================
    // Fields
    // =========================================================================

    private FirebaseAuth mAuth;
    private DatabaseReference mDatabase;
    private String currentRoomCode = null;

    private TextView tvWelcome, tvRoomCode, tvTeacherAvatar, tvTeacherSessionDetails;
    private ImageView ivTeacherAvatar;
    private MaterialButton btnGenerateCode, btnLaunchVr, btnEndSession, btnLogout, btnShareCode, btnViewHistory, btnEditProfile;
    private android.widget.ImageButton btnRefreshParticipants;
    private SwitchMaterial switchMuteAll;
    private android.widget.LinearLayout llParticipants, llPreviousMeetings;
    private TextView tvParticipantsLabel, tvPreviousMeetingsTitle;
    private com.google.firebase.database.DatabaseReference participantsRef;
    private com.google.firebase.database.ValueEventListener participantsListener;

    // =========================================================================
    // Lifecycle
    // =========================================================================

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_teacher_dashboard);

        // Initialize Firebase Auth & DB
        mAuth = FirebaseAuth.getInstance();
        mDatabase = FirebaseDatabase.getInstance().getReference();

        // Bind UI elements
        tvWelcome = findViewById(R.id.tvWelcome);
        tvRoomCode = findViewById(R.id.tvRoomCode);
        tvTeacherAvatar = findViewById(R.id.tvTeacherAvatar);
        tvTeacherSessionDetails = findViewById(R.id.tvTeacherSessionDetails);
        ivTeacherAvatar = findViewById(R.id.ivTeacherAvatar);
        btnGenerateCode = findViewById(R.id.btnGenerateCode);
        btnLaunchVr = findViewById(R.id.btnLaunchVr);
        btnEndSession = findViewById(R.id.btnEndSession);
        switchMuteAll = findViewById(R.id.switchMuteAll);
        tvParticipantsLabel = findViewById(R.id.tvParticipantsLabel);
        llParticipants = findViewById(R.id.llParticipants);
        btnLogout = findViewById(R.id.btnLogout);
        btnShareCode = findViewById(R.id.btnShareCode);
        btnViewHistory = findViewById(R.id.btnViewHistory);
        tvPreviousMeetingsTitle = findViewById(R.id.tvPreviousMeetingsTitle);
        llPreviousMeetings = findViewById(R.id.llPreviousMeetings);
        btnRefreshParticipants = findViewById(R.id.btnRefreshParticipants);
        btnEditProfile = findViewById(R.id.btnEditProfile);

        btnEditProfile.setOnClickListener(v ->
                startActivity(new Intent(TeacherDashboardActivity.this, ProfileEditActivity.class)));
        btnShareCode.setOnClickListener(v -> shareRoomCode());
        btnViewHistory.setOnClickListener(v -> toggleHistoryView());
        btnRefreshParticipants.setOnClickListener(v -> {
            if (currentRoomCode != null) {
                Toast.makeText(this, "Refreshing participants...", Toast.LENGTH_SHORT).show();
                attachParticipantsListener(currentRoomCode);
            }
        });

        // Display the teacher's name in the welcome message
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser != null) {
            tvWelcome.setText(getString(R.string.welcome_teacher) + "\n" + currentUser.getEmail());
            loadTeacherProfile(currentUser.getUid());
        }

        // GENERATE CODE: Create a new session
        btnGenerateCode.setOnClickListener(v -> generateRoomCode());
        
        // Restore session if active
        restoreActiveSession();

        // MUTE ALL: Update Firebase database when toggled
        switchMuteAll.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (currentRoomCode != null) {
                Map<String, Object> updates = new HashMap<>();
                updates.put("isMuted", isChecked);
                if (isChecked) {
                    FirebaseUser user = mAuth.getCurrentUser();
                    updates.put("mutedBy", user != null ? user.getUid() : "");
                    updates.put("mutedAt", System.currentTimeMillis());
                } else {
                    updates.put("mutedBy", null);
                    updates.put("mutedAt", null);
                }

                mDatabase.child("sessions").child(currentRoomCode)
                        .updateChildren(updates)
                        .addOnSuccessListener(unused -> updateParticipantMuteState(isChecked))
                        .addOnFailureListener(e -> Toast.makeText(this, R.string.mute_status_failed, Toast.LENGTH_SHORT).show());
            }
        });

        // LAUNCH VR: Send intent to Unity App
        btnLaunchVr.setOnClickListener(v -> launchUnityApp());
        btnEndSession.setOnClickListener(v -> confirmEndCurrentSession());

        // LOGOUT: Sign out and return to the login screen
        btnLogout.setOnClickListener(v -> confirmLogout());
    }

    // =========================================================================
    // Room Code Generation
    // =========================================================================

    private void generateRoomCode() {
        if (!NetworkUtils.isOnline(this)) {
            Toast.makeText(this, R.string.error_offline, Toast.LENGTH_SHORT).show();
            return;
        }

        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) return;

        btnGenerateCode.setEnabled(false);
        tvRoomCode.setText(R.string.loading);
        findUniqueRoomCode(currentUser, 0);
    }

    private void findUniqueRoomCode(FirebaseUser currentUser, int attempt) {
        if (attempt >= ROOM_CODE_RETRY_LIMIT) {
            btnGenerateCode.setEnabled(true);
            tvRoomCode.setText(R.string.default_room_code);
            Toast.makeText(this, getString(R.string.code_generation_failed, "Could not find an unused code"), Toast.LENGTH_LONG).show();
            return;
        }

        // Generate a random 6-digit code (100000 to 999999)
        int randomCode = 100000 + new Random().nextInt(900000);
        String roomCodeStr = String.valueOf(randomCode);

        mDatabase.child("sessions").child(roomCodeStr)
                .get()
                .addOnSuccessListener(snapshot -> {
                    if (snapshot.exists()) {
                        findUniqueRoomCode(currentUser, attempt + 1);
                    } else {
                        saveRoomCode(currentUser, roomCodeStr);
                    }
                })
                .addOnFailureListener(e -> {
                    btnGenerateCode.setEnabled(true);
                    tvRoomCode.setText(R.string.default_room_code);
                    Toast.makeText(this, getString(R.string.code_generation_failed, e.getMessage()), Toast.LENGTH_LONG).show();
                });
    }

    private void saveRoomCode(FirebaseUser currentUser, String roomCodeStr) {
        // Prepare session data
        Map<String, Object> sessionData = new HashMap<>();
        sessionData.put("teacherId", currentUser.getUid());
        sessionData.put("status", "active");
        sessionData.put("isMuted", false);
        sessionData.put("maxParticipants", MAX_PARTICIPANTS);
        sessionData.put("participantCount", 0);
        // Initialize participants as an empty map
        sessionData.put("participants", new HashMap<>());
        sessionData.put("createdAt", System.currentTimeMillis());
        sessionData.put("updatedAt", System.currentTimeMillis());

        // Save to Firebase at /sessions/{roomCodeStr}
        mDatabase.child("sessions").child(roomCodeStr)
                .setValue(sessionData)
                .addOnCompleteListener(task -> {
                    btnGenerateCode.setEnabled(true);
                    if (task.isSuccessful()) {
                        currentRoomCode = roomCodeStr;
                        tvRoomCode.setText(roomCodeStr);
                        
                        // Reveal In-Session Controls and Intent Bridge
                        switchMuteAll.setVisibility(View.VISIBLE);
                        btnLaunchVr.setVisibility(View.VISIBLE);
                        btnEndSession.setVisibility(View.VISIBLE);
                        btnShareCode.setVisibility(View.VISIBLE);
                        tvParticipantsLabel.setVisibility(View.VISIBLE);
                        llParticipants.setVisibility(View.VISIBLE);
                        btnRefreshParticipants.setVisibility(View.VISIBLE);
                        tvTeacherSessionDetails.setVisibility(View.VISIBLE);
                        updateTeacherSessionDetails("active", 0);

                        // Attach participants listener to update roster UI
                        attachParticipantsListener(currentRoomCode);
                        
                        // Save session to SharedPreferences
                        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putString(PREF_ROOM_CODE, roomCodeStr).apply();
                        
                        Toast.makeText(this, R.string.code_generated_success, Toast.LENGTH_SHORT).show();
                    } else {
                        tvRoomCode.setText(R.string.default_room_code);
                        String errorMsg = task.getException() != null ? task.getException().getMessage() : "Unknown error";
                        Toast.makeText(this, getString(R.string.code_generation_failed, errorMsg), Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void updateParticipantMuteState(boolean isMuted) {
        if (currentRoomCode == null) return;
        mDatabase.child("sessions").child(currentRoomCode).child("participants")
                .get()
                .addOnSuccessListener(snapshot -> {
                    Map<String, Object> updates = new HashMap<>();
                    for (com.google.firebase.database.DataSnapshot child : snapshot.getChildren()) {
                        updates.put(child.getKey() + "/isMuted", isMuted);
                    }
                    if (!updates.isEmpty()) {
                        mDatabase.child("sessions").child(currentRoomCode).child("participants").updateChildren(updates);
                    }
                    Toast.makeText(this, R.string.mute_status_updated, Toast.LENGTH_SHORT).show();
                })
                .addOnFailureListener(e -> Toast.makeText(this, R.string.mute_status_failed, Toast.LENGTH_SHORT).show());
    }

    private void confirmEndCurrentSession() {
        if (currentRoomCode == null) return;
        new AlertDialog.Builder(this)
                .setTitle(R.string.end_session_confirm_title)
                .setMessage(R.string.end_session_confirm_message)
                .setPositiveButton(R.string.btn_confirm, (dialog, which) -> endCurrentSession(null))
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void endCurrentSession(Runnable afterEnd) {
        if (currentRoomCode == null) return;
        Map<String, Object> updates = new HashMap<>();
        updates.put("status", "closed");
        updates.put("closedAt", System.currentTimeMillis());
        updates.put("updatedAt", System.currentTimeMillis());
        mDatabase.child("sessions").child(currentRoomCode)
                .updateChildren(updates)
                .addOnSuccessListener(unused -> {
                    Toast.makeText(this, R.string.session_ended, Toast.LENGTH_SHORT).show();
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().remove(PREF_ROOM_CODE).apply();
                    switchMuteAll.setVisibility(View.GONE);
                    btnLaunchVr.setVisibility(View.GONE);
                    btnEndSession.setVisibility(View.GONE);
                    btnShareCode.setVisibility(View.GONE);
                    tvParticipantsLabel.setVisibility(View.GONE);
                    llParticipants.setVisibility(View.GONE);
                    btnRefreshParticipants.setVisibility(View.GONE);
                    tvTeacherSessionDetails.setVisibility(View.GONE);
                    tvRoomCode.setText(R.string.default_room_code);
                    currentRoomCode = null;
                    if (afterEnd != null) {
                        afterEnd.run();
                    }
                });
    }

    private void restoreActiveSession() {
        String roomCode = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getString(PREF_ROOM_CODE, "");
        if (android.text.TextUtils.isEmpty(roomCode)) return;

        mDatabase.child("sessions").child(roomCode)
                .addListenerForSingleValueEvent(new com.google.firebase.database.ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull com.google.firebase.database.DataSnapshot snapshot) {
                        if (snapshot.exists() && "active".equals(snapshot.child("status").getValue(String.class))) {
                            currentRoomCode = roomCode;
                            tvRoomCode.setText(roomCode);
                            btnGenerateCode.setEnabled(true);
                            
                            switchMuteAll.setVisibility(View.VISIBLE);
                            btnLaunchVr.setVisibility(View.VISIBLE);
                            btnEndSession.setVisibility(View.VISIBLE);
                            btnShareCode.setVisibility(View.VISIBLE);
                            tvParticipantsLabel.setVisibility(View.VISIBLE);
                            llParticipants.setVisibility(View.VISIBLE);
                            btnRefreshParticipants.setVisibility(View.VISIBLE);
                            tvTeacherSessionDetails.setVisibility(View.VISIBLE);
                            
                            Boolean isMuted = snapshot.child("isMuted").getValue(Boolean.class);
                            switchMuteAll.setChecked(isMuted != null && isMuted);
                            long participantCount = snapshot.child("participants").getChildrenCount();
                            Integer max = snapshot.child("maxParticipants").getValue(Integer.class);
                            updateTeacherSessionDetails("active", participantCount, max != null ? max : MAX_PARTICIPANTS);

                            attachParticipantsListener(currentRoomCode);
                            Toast.makeText(TeacherDashboardActivity.this, R.string.session_restored, Toast.LENGTH_SHORT).show();
                        } else {
                            getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().remove(PREF_ROOM_CODE).apply();
                        }
                    }

                    @Override
                    public void onCancelled(@NonNull com.google.firebase.database.DatabaseError error) {
                    }
                });
    }

    private void attachParticipantsListener(String roomCode) {
        if (participantsRef != null && participantsListener != null) {
            participantsRef.removeEventListener(participantsListener);
        }
        participantsRef = mDatabase.child("sessions").child(roomCode).child("participants");
        participantsListener = new com.google.firebase.database.ValueEventListener() {
            @Override
            public void onDataChange(@NonNull com.google.firebase.database.DataSnapshot snapshot) {
                llParticipants.removeAllViews();
                if (!snapshot.hasChildren()) {
                    TextView empty = new TextView(TeacherDashboardActivity.this);
                    empty.setText(R.string.participant_roster_empty);
                    empty.setTextSize(15f);
                    empty.setPadding(8, 12, 8, 12);
                    llParticipants.addView(empty);
                    return;
                }
                for (com.google.firebase.database.DataSnapshot child : snapshot.getChildren()) {
                    String name = child.child("displayName").getValue(String.class);
                    Boolean isMuted = child.child("isMuted").getValue(Boolean.class);
                    Boolean raised = child.child("raisedHand").getValue(Boolean.class);
                    String participantId = child.getKey();

                    View participantView = getLayoutInflater().inflate(R.layout.item_participant, llParticipants, false);
                    TextView tvName = participantView.findViewById(R.id.tvParticipantName);
                    TextView tvMuted = participantView.findViewById(R.id.tvParticipantMuted);
                    TextView tvStatus = participantView.findViewById(R.id.tvParticipantStatus);
                    MaterialButton btnMuteParticipant = participantView.findViewById(R.id.btnMuteParticipant);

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
                        try {
                            tvName.setTextColor(getResources().getColor(android.R.color.holo_red_dark));
                        } catch (Exception e) {}
                    }

                    btnMuteParticipant.setOnClickListener(v -> setParticipantMuted(participantId, !(isMuted != null && isMuted)));

                    llParticipants.addView(participantView);
                }
                updateTeacherSessionDetails("active", snapshot.getChildrenCount());
            }

            @Override
            public void onCancelled(@NonNull com.google.firebase.database.DatabaseError error) { }
        };
        participantsRef.addValueEventListener(participantsListener);
    }

    // =========================================================================
    // Unity Intent Bridge
    // =========================================================================

    private void launchUnityApp() {
        if (currentRoomCode == null) {
            Toast.makeText(this, R.string.error_no_code_generated, Toast.LENGTH_SHORT).show();
            return;
        }

        FirebaseUser currentUser = mAuth.getCurrentUser();
        String userId = currentUser != null ? currentUser.getUid() : "";
        Intent launchIntent = UnityBridge.createLaunchIntent(this, currentRoomCode, userId, true);
        
        if (launchIntent != null) {
            startActivity(launchIntent);
        } else {
            // Unity app is not installed on this device
            Toast.makeText(this, R.string.error_unity_app_not_installed, Toast.LENGTH_LONG).show();
        }
    }

    private void confirmLogout() {
        if (currentRoomCode == null) {
            signOutToLogin();
            return;
        }

        new AlertDialog.Builder(this)
                .setTitle(R.string.logout_end_session_title)
                .setMessage(R.string.logout_end_session_message)
                .setPositiveButton(R.string.btn_confirm, (dialog, which) -> endCurrentSession(this::signOutToLogin))
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void signOutToLogin() {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().remove(PREF_ROOM_CODE).apply();
        mAuth.signOut();

        Intent intent = new Intent(TeacherDashboardActivity.this, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void setParticipantMuted(String participantId, boolean muted) {
        if (currentRoomCode == null || participantId == null) return;
        mDatabase.child("sessions").child(currentRoomCode).child("participants").child(participantId).child("isMuted")
                .setValue(muted)
                .addOnSuccessListener(unused -> Toast.makeText(this, R.string.participant_mute_updated, Toast.LENGTH_SHORT).show())
                .addOnFailureListener(e -> Toast.makeText(this, R.string.mute_status_failed, Toast.LENGTH_SHORT).show());
    }

    private void updateTeacherSessionDetails(String status, long participantCount) {
        updateTeacherSessionDetails(status, participantCount, MAX_PARTICIPANTS);
    }

    private void updateTeacherSessionDetails(String status, long participantCount, int maxParticipants) {
        if (tvTeacherSessionDetails == null || currentRoomCode == null) return;
        tvTeacherSessionDetails.setText(getString(
                R.string.session_details_teacher,
                currentRoomCode,
                status,
                participantCount,
                maxParticipants));
    }

    @Override
    protected void onResume() {
        super.onResume();
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) return;
        mDatabase.child("users").child(currentUser.getUid()).child("fullName")
                .addListenerForSingleValueEvent(new com.google.firebase.database.ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull com.google.firebase.database.DataSnapshot snapshot) {
                        String name = snapshot.getValue(String.class);
                        String display = (name != null && !name.isEmpty()) ? name : currentUser.getEmail();
                        tvWelcome.setText(getString(R.string.welcome_teacher) + "\n" + display);
                    }
                    @Override
                    public void onCancelled(@NonNull com.google.firebase.database.DatabaseError error) {}
                });
    }

    private void loadTeacherProfile(String uid) {
        mDatabase.child("users").child(uid).addListenerForSingleValueEvent(new com.google.firebase.database.ValueEventListener() {
            @Override
            public void onDataChange(@NonNull com.google.firebase.database.DataSnapshot snapshot) {
                String avatarId = snapshot.child("avatarId").getValue(String.class);
                if (android.text.TextUtils.isEmpty(avatarId)) {
                    avatarId = "No avatar selected";
                }
                tvTeacherAvatar.setText(getString(R.string.label_selected_avatar) + ": " + avatarId);
                ivTeacherAvatar.setImageResource(getAvatarIcon(avatarId));
            }

            @Override
            public void onCancelled(@NonNull com.google.firebase.database.DatabaseError error) {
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

    // =========================================================================
    // Share & History Enhancements
    // =========================================================================

    private void shareRoomCode() {
        if (currentRoomCode == null) return;
        String shareBody = getString(R.string.share_code_text, currentRoomCode);
        Intent sharingIntent = new Intent(android.content.Intent.ACTION_SEND);
        sharingIntent.setType("text/plain");
        sharingIntent.putExtra(android.content.Intent.EXTRA_TEXT, shareBody);
        startActivity(Intent.createChooser(sharingIntent, "Share Room Code"));
    }

    private boolean isHistoryVisible = false;

    private void toggleHistoryView() {
        isHistoryVisible = !isHistoryVisible;
        if (isHistoryVisible) {
            tvPreviousMeetingsTitle.setVisibility(View.VISIBLE);
            llPreviousMeetings.setVisibility(View.VISIBLE);
            btnViewHistory.setText("Hide History");
            loadPreviousSessions();
        } else {
            tvPreviousMeetingsTitle.setVisibility(View.GONE);
            llPreviousMeetings.setVisibility(View.GONE);
            btnViewHistory.setText(R.string.btn_view_history);
        }
    }

    private void loadPreviousSessions() {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) return;

        // Fetch all sessions and filter client-side (avoids needing a Firebase .indexOn rule)
        mDatabase.child("sessions")
                .addListenerForSingleValueEvent(new com.google.firebase.database.ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull com.google.firebase.database.DataSnapshot snapshot) {
                        llPreviousMeetings.removeAllViews();
                        boolean hasMeetings = false;
                        java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("MMM dd, yyyy hh:mm a", java.util.Locale.getDefault());

                        for (com.google.firebase.database.DataSnapshot sessionSnapshot : snapshot.getChildren()) {
                            String status = sessionSnapshot.child("status").getValue(String.class);
                            String teacherId = sessionSnapshot.child("teacherId").getValue(String.class);
                            // Only show closed sessions that belong to this teacher
                            if ("closed".equals(status) && currentUser.getUid().equals(teacherId)) {
                                hasMeetings = true;
                                View sessionView = getLayoutInflater().inflate(R.layout.item_previous_session, llPreviousMeetings, false);
                                
                                TextView tvCode = sessionView.findViewById(R.id.tvSessionCode);
                                TextView tvDate = sessionView.findViewById(R.id.tvSessionDate);
                                TextView tvCount = sessionView.findViewById(R.id.tvParticipantCount);
                                TextView tvParticipants = sessionView.findViewById(R.id.tvSessionParticipants);

                                String code = sessionSnapshot.getKey();
                                Long createdAt = sessionSnapshot.child("createdAt").getValue(Long.class);
                                
                                tvCode.setText(code);
                                if (createdAt != null) {
                                    tvDate.setText(sdf.format(new java.util.Date(createdAt)));
                                }

                                long count = sessionSnapshot.child("participants").getChildrenCount();
                                tvCount.setText(getString(R.string.label_participants_count, count));

                                StringBuilder pNames = new StringBuilder();
                                for (com.google.firebase.database.DataSnapshot pSnap : sessionSnapshot.child("participants").getChildren()) {
                                    String pName = pSnap.child("displayName").getValue(String.class);
                                    if (pName != null) {
                                        if (pNames.length() > 0) pNames.append(", ");
                                        pNames.append(pName);
                                    }
                                }
                                tvParticipants.setText(pNames.length() > 0 ? pNames.toString() : "No participants joined");

                                llPreviousMeetings.addView(sessionView);
                            }
                        }

                        if (!hasMeetings) {
                            TextView empty = new TextView(TeacherDashboardActivity.this);
                            empty.setText(R.string.no_previous_meetings);
                            empty.setPadding(8, 12, 8, 12);
                            llPreviousMeetings.addView(empty);
                        }
                    }

                    @Override
                    public void onCancelled(@NonNull com.google.firebase.database.DatabaseError error) {
                    }
                });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (participantsRef != null && participantsListener != null) {
            participantsRef.removeEventListener(participantsListener);
        }
    }
}
