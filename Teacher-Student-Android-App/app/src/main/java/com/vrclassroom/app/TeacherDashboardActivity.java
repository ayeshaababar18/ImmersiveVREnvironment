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
import android.text.TextUtils;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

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

    private TextView tvWelcome, tvRoomCode, tvTeacherSessionDetails;
    private MaterialButton btnGenerateCode, btnLaunchVr, btnEndSession, btnLogout, btnShareCode, btnViewHistory, btnEditProfile;
    private android.widget.ImageButton btnRefreshParticipants;
    private SwitchMaterial switchMuteAll;
    private android.widget.LinearLayout llParticipants, llPreviousMeetings;
    private TextView tvParticipantsLabel, tvPreviousMeetingsTitle;
    private com.google.firebase.database.DatabaseReference participantsRef;
    private com.google.firebase.database.ValueEventListener participantsListener;

    // Class management fields
    private MaterialButton btnCreateClass;
    private LinearLayout llClassesList;
    private TextView tvNoClasses;
    private ValueEventListener classesListener;
    private DatabaseReference classesRef;
    private String linkedClassId = null;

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
        tvTeacherSessionDetails = findViewById(R.id.tvTeacherSessionDetails);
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
        btnCreateClass = findViewById(R.id.btnCreateClass);
        llClassesList = findViewById(R.id.llClassesList);
        tvNoClasses = findViewById(R.id.tvNoClasses);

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
        }

        // CLASS MANAGEMENT
        btnCreateClass.setOnClickListener(v -> showCreateClassDialog());
        loadTeacherClasses();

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

        // Navigation Bar wiring
        View navHome = findViewById(R.id.navHome);
        View navProfile = findViewById(R.id.navProfile);
        View navLogout = findViewById(R.id.navLogout);
        
        if (navHome != null) {
            navHome.setOnClickListener(v -> {
                // Already on home/dashboard
                Toast.makeText(this, "Home", Toast.LENGTH_SHORT).show();
            });
        }
        if (navProfile != null) {
            navProfile.setOnClickListener(v -> startActivity(new Intent(TeacherDashboardActivity.this, ProfileEditActivity.class)));
        }
        if (navLogout != null) {
            navLogout.setOnClickListener(v -> confirmLogout());
        }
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
                        updates.put(child.getKey() + "/mutedByTeacher", isMuted);
                        updates.put(child.getKey() + "/muteNoticeAt", System.currentTimeMillis());
                        updates.put(child.getKey() + "/muteNotice", isMuted ? "muted" : "unmuted");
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
        Map<String, Object> updates = new HashMap<>();
        updates.put("isMuted", muted);
        updates.put("mutedByTeacher", muted);
        updates.put("studentMuted", false);
        updates.put("muteNotice", muted ? "muted" : "unmuted");
        updates.put("muteNoticeAt", System.currentTimeMillis());
        mDatabase.child("sessions").child(currentRoomCode).child("participants").child(participantId)
                .updateChildren(updates)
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
        if (classesRef != null && classesListener != null) {
            classesRef.removeEventListener(classesListener);
        }
    }

    // =========================================================================
    // Class Management
    // =========================================================================

    private void showCreateClassDialog() {
        EditText input = new EditText(this);
        input.setHint(R.string.dialog_create_class_hint);
        input.setPadding(48, 32, 48, 16);
        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_create_class_title)
                .setView(input)
                .setPositiveButton(R.string.btn_create_class, (dialog, which) -> {
                    String name = input.getText().toString().trim();
                    if (TextUtils.isEmpty(name)) {
                        Toast.makeText(this, R.string.error_empty_class_name, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    createClass(name);
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void createClass(String className) {
        FirebaseUser user = mAuth.getCurrentUser();
        if (user == null) return;
        String classId = mDatabase.child("classes").push().getKey();
        if (classId == null) return;

        Map<String, Object> classData = new HashMap<>();
        classData.put("name", className);
        classData.put("teacherId", user.getUid());
        classData.put("createdAt", System.currentTimeMillis());
        classData.put("activeSessionCode", null);
        classData.put("status", "idle");

        Map<String, Object> updates = new HashMap<>();
        updates.put("classes/" + classId, classData);
        updates.put("users/" + user.getUid() + "/classes/" + classId, true);

        mDatabase.updateChildren(updates)
                .addOnSuccessListener(unused -> Toast.makeText(this, R.string.class_created_success, Toast.LENGTH_SHORT).show())
                .addOnFailureListener(e -> Toast.makeText(this, "Failed: " + e.getMessage(), Toast.LENGTH_SHORT).show());
    }

    private void loadTeacherClasses() {
        FirebaseUser user = mAuth.getCurrentUser();
        if (user == null) return;
        classesRef = mDatabase.child("users").child(user.getUid()).child("classes");
        classesListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                llClassesList.removeAllViews();
                if (!snapshot.exists() || !snapshot.hasChildren()) {
                    tvNoClasses.setVisibility(View.VISIBLE);
                    return;
                }
                tvNoClasses.setVisibility(View.GONE);
                for (DataSnapshot entry : snapshot.getChildren()) {
                    String classId = entry.getKey();
                    loadClassCard(classId);
                }
            }
            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        classesRef.addValueEventListener(classesListener);
    }

    private void loadClassCard(String classId) {
        mDatabase.child("classes").child(classId)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snap) {
                        if (!snap.exists()) return;
                        String name = snap.child("name").getValue(String.class);
                        String status = snap.child("status").getValue(String.class);
                        long enrolled = snap.child("enrolledStudents").getChildrenCount();

                        View card = getLayoutInflater().inflate(R.layout.item_teacher_class, llClassesList, false);
                        TextView tvName = card.findViewById(R.id.tvClassName);
                        TextView tvCount = card.findViewById(R.id.tvEnrolledCount);
                        TextView tvBadge = card.findViewById(R.id.tvClassStatusBadge);
                        MaterialButton btnEnroll = card.findViewById(R.id.btnEnrollStudent);
                        MaterialButton btnStart = card.findViewById(R.id.btnStartSession);

                        tvName.setText(name != null ? name : classId);
                        tvCount.setText(getString(R.string.label_students_enrolled, (int) enrolled));

                        boolean isLive = "in_session".equals(status);
                        tvBadge.setText(isLive ? R.string.status_in_session : R.string.status_idle);
                        tvBadge.setTextColor(getResources().getColor(isLive ? R.color.color_live : R.color.color_idle));
                        btnStart.setText(isLive ? "End Session" : getString(R.string.btn_start_class_session));

                        btnEnroll.setOnClickListener(v -> showEnrollStudentDialog(classId));
                        btnStart.setOnClickListener(v -> {
                            if (isLive) endClassSession(classId);
                            else startClassSession(classId);
                        });

                        llClassesList.addView(card);
                    }
                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {}
                });
    }

    private void showEnrollStudentDialog(String classId) {
        EditText input = new EditText(this);
        input.setHint(R.string.dialog_enroll_student_hint);
        input.setPadding(48, 32, 48, 16);
        input.setInputType(android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_enroll_student_title)
                .setView(input)
                .setPositiveButton(R.string.btn_enroll_student, (dialog, which) -> {
                    String email = input.getText().toString().trim();
                    if (TextUtils.isEmpty(email)) {
                        Toast.makeText(this, R.string.error_empty_student_email, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    enrollStudentByEmail(classId, email);
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void enrollStudentByEmail(String classId, String email) {
        mDatabase.child("users").orderByChild("email").equalTo(email)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (!snapshot.exists()) {
                            Toast.makeText(TeacherDashboardActivity.this, R.string.error_student_not_found, Toast.LENGTH_SHORT).show();
                            return;
                        }
                        for (DataSnapshot userSnap : snapshot.getChildren()) {
                            String studentUid = userSnap.getKey();
                            String role = userSnap.child("role").getValue(String.class);
                            if (!"student".equals(role)) {
                                Toast.makeText(TeacherDashboardActivity.this, "This user is not a student", Toast.LENGTH_SHORT).show();
                                return;
                            }
                            Map<String, Object> updates = new HashMap<>();
                            updates.put("enrollments/" + studentUid + "/" + classId, true);
                            updates.put("classes/" + classId + "/enrolledStudents/" + studentUid, true);
                            mDatabase.updateChildren(updates)
                                    .addOnSuccessListener(u -> {
                                        Toast.makeText(TeacherDashboardActivity.this, R.string.student_enrolled_success, Toast.LENGTH_SHORT).show();
                                        loadTeacherClasses();
                                    })
                                    .addOnFailureListener(e -> Toast.makeText(TeacherDashboardActivity.this, "Failed: " + e.getMessage(), Toast.LENGTH_SHORT).show());
                            return;
                        }
                    }
                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        Toast.makeText(TeacherDashboardActivity.this, R.string.error_db, Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void startClassSession(String classId) {
        if (currentRoomCode == null) {
            Toast.makeText(this, "Please generate a room code first", Toast.LENGTH_SHORT).show();
            return;
        }
        linkedClassId = classId;
        Map<String, Object> updates = new HashMap<>();
        updates.put("classes/" + classId + "/activeSessionCode", currentRoomCode);
        updates.put("classes/" + classId + "/status", "in_session");
        mDatabase.updateChildren(updates)
                .addOnSuccessListener(u -> {
                    Toast.makeText(this, "Class session started", Toast.LENGTH_SHORT).show();
                    loadTeacherClasses();
                })
                .addOnFailureListener(e -> Toast.makeText(this, "Failed: " + e.getMessage(), Toast.LENGTH_SHORT).show());
    }

    private void endClassSession(String classId) {
        Map<String, Object> updates = new HashMap<>();
        updates.put("classes/" + classId + "/activeSessionCode", null);
        updates.put("classes/" + classId + "/status", "idle");
        mDatabase.updateChildren(updates)
                .addOnSuccessListener(u -> {
                    if (classId.equals(linkedClassId)) linkedClassId = null;
                    Toast.makeText(this, "Class session ended", Toast.LENGTH_SHORT).show();
                    loadTeacherClasses();
                });
    }
}
