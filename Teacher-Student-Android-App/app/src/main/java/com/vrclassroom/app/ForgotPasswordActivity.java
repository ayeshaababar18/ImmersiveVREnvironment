package com.vrclassroom.app;

// =============================================================================
// ForgotPasswordActivity.java — Firebase Password Reset Screen
// =============================================================================
// This activity allows users to request a password reset email via Firebase Auth.
//
// Part of: Identity Layer (Ismail's tasks)
// =============================================================================

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.TextUtils;
import android.util.Patterns;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

public class ForgotPasswordActivity extends AppCompatActivity {

    public static final String EXTRA_EMAIL = "extra_email";

    // =========================================================================
    // Fields
    // =========================================================================

    private FirebaseAuth mAuth;
    private DatabaseReference mDatabase;

    private TextInputLayout tilEmail;
    private TextInputEditText etEmail;
    private MaterialButton btnSendResetLink;
    private ProgressBar progressBar;
    private TextView tvBackToLogin;

    // =========================================================================
    // Lifecycle
    // =========================================================================

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_forgot_password);

        mAuth = FirebaseAuth.getInstance();
        mDatabase = FirebaseDatabase.getInstance().getReference();

        initViews();
        setupClickListeners();

        String prefillEmail = getIntent().getStringExtra(EXTRA_EMAIL);
        if (prefillEmail != null && !prefillEmail.trim().isEmpty()) {
            etEmail.setText(prefillEmail.trim());
            etEmail.setSelection(etEmail.getText() != null ? etEmail.getText().length() : 0);
        }
    }

    private void initViews() {
        tilEmail         = findViewById(R.id.tilEmail);
        etEmail          = findViewById(R.id.etEmail);
        btnSendResetLink = findViewById(R.id.btnSendResetLink);
        progressBar      = findViewById(R.id.progressBar);
        tvBackToLogin    = findViewById(R.id.tvBackToLogin);
    }

    private void setupClickListeners() {
        btnSendResetLink.setOnClickListener(v -> attemptPasswordReset());

        tvBackToLogin.setOnClickListener(v -> {
            startActivity(new Intent(ForgotPasswordActivity.this, LoginActivity.class));
            finish();
        });
    }

    // =========================================================================
    // Reset Logic
    // =========================================================================

    private void attemptPasswordReset() {
        tilEmail.setError(null);
        String email = etEmail.getText().toString().trim();

        if (TextUtils.isEmpty(email)) {
            tilEmail.setError(getString(R.string.error_empty_email));
            Toast.makeText(this, R.string.error_empty_email, Toast.LENGTH_SHORT).show();
            etEmail.requestFocus();
            return;
        }

        if (!EmailValidator.isValidEmail(email)) {
            tilEmail.setError(getString(R.string.error_invalid_email));
            Toast.makeText(this, R.string.error_invalid_email, Toast.LENGTH_SHORT).show();
            etEmail.requestFocus();
            return;
        }

        showLoading(true);

        // First confirm the email exists in the app's user database.
        // This catches typos or emails that were never registered in this app.
        mDatabase.child("users")
                .orderByChild("email")
                .equalTo(email)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(DataSnapshot snapshot) {
                        if (!snapshot.exists()) {
                            showLoading(false);
                            tilEmail.setError(getString(R.string.error_reset_email_not_found));
                            Toast.makeText(ForgotPasswordActivity.this, R.string.error_reset_email_not_found, Toast.LENGTH_SHORT).show();
                            etEmail.requestFocus();
                            return;
                        }

                        sendResetEmail(email);
                    }

                    @Override
                    public void onCancelled(DatabaseError error) {
                        showLoading(false);
                        Toast.makeText(ForgotPasswordActivity.this,
                                getString(R.string.error_db),
                                Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void sendResetEmail(String email) {
        mAuth.sendPasswordResetEmail(email)
            .addOnCompleteListener(this, task -> {
                showLoading(false);
                if (task.isSuccessful()) {
                    Toast.makeText(this, R.string.reset_link_sent, Toast.LENGTH_LONG).show();
                    // Go back to Login
                    startActivity(new Intent(ForgotPasswordActivity.this, LoginActivity.class));
                    finish();
                } else {
                    String friendlyMsg = FirebaseErrorParser.getFriendlyErrorMessage(task.getException(), this);
                    Toast.makeText(this, friendlyMsg, Toast.LENGTH_LONG).show();
                }
            });
    }

    private void showLoading(boolean isLoading) {
        progressBar.setVisibility(isLoading ? View.VISIBLE : View.GONE);
        btnSendResetLink.setEnabled(!isLoading);
    }
}
