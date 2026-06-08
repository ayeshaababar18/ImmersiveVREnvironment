package com.vrclassroom.app;

// =============================================================================
// StudentHomeActivity.java — Student's Landing Page (Placeholder)
// =============================================================================
// Current functionality:
//   • Displays a welcome message with the student's email
//   • Provides a logout button
//
// Future tasks (Mujtaba) will add:
//   • Session Keypad UI (6-digit room code entry)
//   • Student 3D Avatar Selector integration
//
// Part of: Identity Layer & Student Ecosystem (Mujtaba's tasks)
// =============================================================================

import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

public class StudentHomeActivity extends AppCompatActivity {

    // =========================================================================
    // Fields
    // =========================================================================

    private FirebaseAuth mAuth;

    private TextView tvWelcome;
    private MaterialButton btnEditProfile;
    private MaterialButton btnJoinSession;
    private MaterialButton btnLogout;

    // =========================================================================
    // Lifecycle
    // =========================================================================

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_student_home);

        // Initialize Firebase Auth
        mAuth = FirebaseAuth.getInstance();

        // Bind UI elements
        tvWelcome = findViewById(R.id.tvWelcome);
        btnEditProfile = findViewById(R.id.btnEditProfile);
        btnJoinSession = findViewById(R.id.btnJoinSession);
        btnLogout = findViewById(R.id.btnLogout);

        // Display the student's email in the welcome message
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser != null) {
            String welcomeText = getString(R.string.welcome_student)
                    + "\n" + currentUser.getEmail();
            tvWelcome.setText(welcomeText);
        }

        // EDIT PROFILE: Navigate to ProfileEditActivity
        btnEditProfile.setOnClickListener(v -> {
            startActivity(new Intent(StudentHomeActivity.this, ProfileEditActivity.class));
        });

        // JOIN SESSION: Navigate to JoinSessionActivity
        btnJoinSession.setOnClickListener(v -> {
            startActivity(new Intent(StudentHomeActivity.this, JoinSessionActivity.class));
        });

        // LOGOUT: Sign out and return to the login screen
        btnLogout.setOnClickListener(v -> {
            mAuth.signOut();

            // Navigate back to LoginActivity and clear the entire back stack
            Intent intent = new Intent(StudentHomeActivity.this,
                                       LoginActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                          | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
        });
    }
}
