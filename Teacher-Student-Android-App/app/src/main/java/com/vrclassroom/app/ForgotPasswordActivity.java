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

public class ForgotPasswordActivity extends AppCompatActivity {

    // =========================================================================
    // Fields
    // =========================================================================

    private FirebaseAuth mAuth;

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

        initViews();
        setupClickListeners();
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
            etEmail.requestFocus();
            return;
        }

        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            tilEmail.setError(getString(R.string.error_invalid_email));
            etEmail.requestFocus();
            return;
        }

        showLoading(true);

        mAuth.sendPasswordResetEmail(email)
            .addOnCompleteListener(this, task -> {
                showLoading(false);
                if (task.isSuccessful()) {
                    Toast.makeText(this, R.string.reset_link_sent, Toast.LENGTH_LONG).show();
                    // Go back to Login
                    startActivity(new Intent(ForgotPasswordActivity.this, LoginActivity.class));
                    finish();
                } else {
                    String errorMsg = task.getException() != null
                            ? task.getException().getMessage()
                            : "Unknown error";
                    Toast.makeText(this,
                            getString(R.string.reset_link_failed, errorMsg),
                            Toast.LENGTH_LONG).show();
                }
            });
    }

    private void showLoading(boolean isLoading) {
        progressBar.setVisibility(isLoading ? View.VISIBLE : View.GONE);
        btnSendResetLink.setEnabled(!isLoading);
    }
}
