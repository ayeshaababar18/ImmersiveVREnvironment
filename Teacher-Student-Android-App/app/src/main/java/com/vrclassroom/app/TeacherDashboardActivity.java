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
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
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

    // =========================================================================
    // Fields
    // =========================================================================

    private FirebaseAuth mAuth;
    private DatabaseReference mDatabase;
    private String currentRoomCode = null;

    private TextView tvWelcome, tvRoomCode;
    private MaterialButton btnGenerateCode, btnLaunchVr, btnLogout, btnEditProfile;
    private SwitchMaterial switchMuteAll;
    private android.widget.LinearLayout llParticipants;
    private TextView tvParticipantsLabel;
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
        btnGenerateCode = findViewById(R.id.btnGenerateCode);
        btnLaunchVr = findViewById(R.id.btnLaunchVr);
        switchMuteAll = findViewById(R.id.switchMuteAll);
        tvParticipantsLabel = findViewById(R.id.tvParticipantsLabel);
        llParticipants = findViewById(R.id.llParticipants);
        btnLogout = findViewById(R.id.btnLogout);
        btnEditProfile = findViewById(R.id.btnEditProfile);

        // EDIT PROFILE: Open profile editor
        btnEditProfile.setOnClickListener(v ->
                startActivity(new Intent(TeacherDashboardActivity.this, ProfileEditActivity.class)));

        // GENERATE CODE: Create a new session
        btnGenerateCode.setOnClickListener(v -> generateRoomCode());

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
                        .addOnFailureListener(e -> Toast.makeText(this, R.string.mute_status_failed, Toast.LENGTH_SHORT).show());
            }
        });

        // LAUNCH VR: Send intent to Unity App
        btnLaunchVr.setOnClickListener(v -> launchUnityApp());

        // LOGOUT: Sign out and return to the login screen
        btnLogout.setOnClickListener(v -> {
            mAuth.signOut();

            // Navigate back to LoginActivity and clear the entire back stack
            Intent intent = new Intent(TeacherDashboardActivity.this,
                    LoginActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadTeacherName();
    }

    private void loadTeacherName() {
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
                    public void onCancelled(@NonNull com.google.firebase.database.DatabaseError error) {
                        tvWelcome.setText(getString(R.string.welcome_teacher) + "\n" + currentUser.getEmail());
                    }
                });
    }

    // =========================================================================
    // Room Code Generation
    // =========================================================================

    private void generateRoomCode() {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) return;

        btnGenerateCode.setEnabled(false);
        tvRoomCode.setText(R.string.loading);

        // Generate a random 6-digit code (100000 to 999999)
        int randomCode = 100000 + new Random().nextInt(900000);
        String roomCodeStr = String.valueOf(randomCode);

        // Prepare session data
        Map<String, Object> sessionData = new HashMap<>();
        sessionData.put("teacherId", currentUser.getUid());
        sessionData.put("status", "waiting");
        sessionData.put("isMuted", false);
        // Initialize participants as an empty map
        sessionData.put("participants", new HashMap<>());
        sessionData.put("createdAt", System.currentTimeMillis());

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
                        tvParticipantsLabel.setVisibility(View.VISIBLE);
                        llParticipants.setVisibility(View.VISIBLE);

                        // Attach participants listener to update roster UI
                        attachParticipantsListener(currentRoomCode);
                        
                        Toast.makeText(this, R.string.code_generated_success, Toast.LENGTH_SHORT).show();
                    } else {
                        tvRoomCode.setText(R.string.default_room_code);
                        String errorMsg = task.getException() != null ? task.getException().getMessage() : "Unknown error";
                        Toast.makeText(this, getString(R.string.code_generation_failed, errorMsg), Toast.LENGTH_LONG).show();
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
                for (com.google.firebase.database.DataSnapshot child : snapshot.getChildren()) {
                    String name = child.child("displayName").getValue(String.class);
                    Boolean isMuted = child.child("isMuted").getValue(Boolean.class);
                    Boolean raised = child.child("raisedHand").getValue(Boolean.class);

                    StringBuilder line = new StringBuilder();
                    line.append(name != null ? name : "(unknown)");
                    if (isMuted != null && isMuted) line.append(" — muted");
                    if (raised != null && raised) line.append(" — raised hand");

                    TextView tv = new TextView(TeacherDashboardActivity.this);
                    tv.setText(line.toString());
                    tv.setTextSize(16f);
                    tv.setPadding(8,8,8,8);
                    llParticipants.addView(tv);
                }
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

        // Use the agreed-upon package name for the Unity application
        Intent launchIntent = getPackageManager().getLaunchIntentForPackage("com.cust.vrenvironment");
        
        if (launchIntent != null) {
            // Pass the 6-digit room code to Unity
            launchIntent.putExtra("ROOM_CODE", currentRoomCode);
            startActivity(launchIntent);
        } else {
            // Unity app is not installed on this device
            Toast.makeText(this, R.string.error_unity_app_not_installed, Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (participantsRef != null && participantsListener != null) {
            participantsRef.removeEventListener(participantsListener);
        }
    }
}
