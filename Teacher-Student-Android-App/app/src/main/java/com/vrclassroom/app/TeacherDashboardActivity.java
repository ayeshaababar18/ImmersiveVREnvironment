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
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

public class TeacherDashboardActivity extends AppCompatActivity {

    // =========================================================================
    // Fields
    // =========================================================================

    private FirebaseAuth mAuth;

    private TextView tvWelcome;
    private MaterialButton btnLogout;

    // =========================================================================
    // Lifecycle
    // =========================================================================

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_teacher_dashboard);

        // Initialize Firebase Auth
        mAuth = FirebaseAuth.getInstance();

        // Bind UI elements
        tvWelcome = findViewById(R.id.tvWelcome);
        btnLogout = findViewById(R.id.btnLogout);

        // Display the teacher's email in the welcome message
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser != null) {
            String welcomeText = getString(R.string.welcome_teacher)
                    + "\n" + currentUser.getEmail();
            tvWelcome.setText(welcomeText);
        }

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
}
