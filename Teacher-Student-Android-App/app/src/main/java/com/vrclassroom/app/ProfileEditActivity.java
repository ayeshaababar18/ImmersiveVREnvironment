package com.vrclassroom.app;

// =============================================================================
// ProfileEditActivity.java — User Profile Editor
// =============================================================================
// This activity allows the user to view their email/role and update their
// display name. Changes are saved to /users/{uid}/displayName in the database.
//
// Part of: Identity Layer (Ismail's tasks)
// =============================================================================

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

public class ProfileEditActivity extends AppCompatActivity {

    // =========================================================================
    // Fields
    // =========================================================================

    private FirebaseAuth mAuth;
    private DatabaseReference mDatabase;
    private String currentUid;

    private TextView tvProfileEmail, tvProfileRole;
    private TextInputLayout tilDisplayName;
    private TextInputEditText etDisplayName;
    private MaterialButton btnSaveProfile;
    private ProgressBar progressBar;

    // =========================================================================
    // Lifecycle
    // =========================================================================

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile_edit);

        mAuth = FirebaseAuth.getInstance();
        mDatabase = FirebaseDatabase.getInstance().getReference();
        
        FirebaseUser user = mAuth.getCurrentUser();
        if (user == null) {
            // User shouldn't be here if not logged in
            finish();
            return;
        }
        currentUid = user.getUid();

        initViews();
        setupClickListeners();
        loadProfileData();
    }

    private void initViews() {
        tvProfileEmail  = findViewById(R.id.tvProfileEmail);
        tvProfileRole   = findViewById(R.id.tvProfileRole);
        tilDisplayName  = findViewById(R.id.tilDisplayName);
        etDisplayName   = findViewById(R.id.etDisplayName);
        btnSaveProfile  = findViewById(R.id.btnSaveProfile);
        progressBar     = findViewById(R.id.progressBar);
    }

    private void setupClickListeners() {
        btnSaveProfile.setOnClickListener(v -> saveProfileData());
    }

    // =========================================================================
    // Data Operations
    // =========================================================================

    private void loadProfileData() {
        showLoading(true);

        mDatabase.child("users").child(currentUid)
            .addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    showLoading(false);
                    if (snapshot.exists()) {
                        String email = snapshot.child("email").getValue(String.class);
                        String role = snapshot.child("role").getValue(String.class);
                        String displayName = snapshot.child("displayName").getValue(String.class);

                        tvProfileEmail.setText(email != null ? email : "No Email");
                        tvProfileRole.setText(role != null ? role.toUpperCase() : "Unknown Role");
                        if (displayName != null) {
                            etDisplayName.setText(displayName);
                        }
                    }
                }

                @Override
                public void onCancelled(@NonNull DatabaseError error) {
                    showLoading(false);
                    Toast.makeText(ProfileEditActivity.this,
                            getString(R.string.profile_load_failed, error.getMessage()),
                            Toast.LENGTH_LONG).show();
                }
            });
    }

    private void saveProfileData() {
        tilDisplayName.setError(null);
        String displayName = etDisplayName.getText().toString().trim();

        if (TextUtils.isEmpty(displayName)) {
            tilDisplayName.setError(getString(R.string.error_empty_display_name));
            etDisplayName.requestFocus();
            return;
        }

        showLoading(true);

        mDatabase.child("users").child(currentUid).child("displayName")
            .setValue(displayName)
            .addOnCompleteListener(task -> {
                showLoading(false);
                if (task.isSuccessful()) {
                    Toast.makeText(this, R.string.profile_save_success, Toast.LENGTH_SHORT).show();
                    finish(); // Return to dashboard
                } else {
                    String errorMsg = task.getException() != null
                            ? task.getException().getMessage()
                            : "Unknown error";
                    Toast.makeText(this,
                            getString(R.string.profile_save_failed, errorMsg),
                            Toast.LENGTH_LONG).show();
                }
            });
    }

    private void showLoading(boolean isLoading) {
        progressBar.setVisibility(isLoading ? View.VISIBLE : View.GONE);
        btnSaveProfile.setEnabled(!isLoading);
        etDisplayName.setEnabled(!isLoading);
    }
}
