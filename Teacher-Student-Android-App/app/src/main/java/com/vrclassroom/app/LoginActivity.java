package com.vrclassroom.app;

// =============================================================================
// LoginActivity.java — Firebase Authentication Login Screen
// =============================================================================
// This activity handles user login via Firebase Auth (email/password).
// After successful authentication, it reads the user's role from Firebase
// Realtime Database and routes them to the appropriate dashboard:
//   • Teacher → TeacherDashboardActivity
//   • Student → StudentHomeActivity
//
// Part of: Identity Layer & Teacher Ecosystem (Ismail's tasks)
// =============================================================================

import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.TextUtils;
import android.util.Patterns;
import android.view.View;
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
import com.google.firebase.database.ValueEventListener;
import com.google.firebase.FirebaseApp;
import com.google.firebase.appcheck.FirebaseAppCheck;
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory;

public class LoginActivity extends AppCompatActivity {

    // =========================================================================
    // Fields — Firebase instances and UI references
    // =========================================================================

    /** Firebase Auth instance — handles email/password sign-in */
    private FirebaseAuth mAuth;

    /** Firebase Realtime Database reference — reads user role after login */
    private DatabaseReference mDatabase;

    // UI elements
    private TextInputLayout tilEmail, tilPassword;
    private TextInputEditText etEmail, etPassword;
    private MaterialButton btnLogin;
    private ProgressBar progressBar;
    private TextView tvRegisterLink;
    private TextView tvForgotPassword;

    // =========================================================================
    // Lifecycle
    // =========================================================================

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        // Initialize Firebase
        FirebaseApp.initializeApp(this);
        FirebaseAppCheck firebaseAppCheck = FirebaseAppCheck.getInstance();
        firebaseAppCheck.installAppCheckProviderFactory(
                PlayIntegrityAppCheckProviderFactory.getInstance());
        
        mAuth = FirebaseAuth.getInstance();
        mDatabase = FirebaseDatabase.getInstance().getReference();

        // Bind UI elements to their XML counterparts
        initViews();

        // Set up click listeners
        setupClickListeners();

        captureInviteFromIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        captureInviteFromIntent(intent);
    }

    private void captureInviteFromIntent(Intent intent) {
        if (intent == null) return;
        String code = intent.getStringExtra("inviteCode");
        if (TextUtils.isEmpty(code) && intent.getData() != null) {
            Uri data = intent.getData();
            code = data.getQueryParameter("code");
        }
        if (!TextUtils.isEmpty(code)) {
            JoinCodeValidator.Result r = JoinCodeValidator.validate(code);
            if (r.ok) {
                getSharedPreferences("VRClassroomInvitePrefs", MODE_PRIVATE)
                        .edit()
                        .putString("pending_invite_code", r.code)
                        .apply();
            }
        }
    }

    @Override
    protected void onStart() {
        super.onStart();

        // AUTO-LOGIN: If the user is already signed in, skip the login screen
        // and route them directly to their role-appropriate dashboard.
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser != null) {
            routeUserByRole(currentUser.getUid());
        }
    }

    // =========================================================================
    // View Initialization
    // =========================================================================

    /**
     * Binds all UI elements from the XML layout to Java fields.
     * Called once during onCreate().
     */
    private void initViews() {
        tilEmail         = findViewById(R.id.tilEmail);
        tilPassword      = findViewById(R.id.tilPassword);
        etEmail          = findViewById(R.id.etEmail);
        etPassword       = findViewById(R.id.etPassword);
        btnLogin         = findViewById(R.id.btnLogin);
        progressBar      = findViewById(R.id.progressBar);
        tvRegisterLink   = findViewById(R.id.tvRegisterLink);
        tvForgotPassword = findViewById(R.id.tvForgotPassword);
    }

    // =========================================================================
    // Click Listeners
    // =========================================================================

    /**
     * Wires up the Login button and the Register navigation link.
     */
    private void setupClickListeners() {

        // LOGIN BUTTON: Validate inputs, then attempt Firebase sign-in
        btnLogin.setOnClickListener(v -> attemptLogin());

        // REGISTER LINK: Navigate to RegisterActivity
        tvRegisterLink.setOnClickListener(v -> {
            startActivity(new Intent(LoginActivity.this, RegisterActivity.class));
            finish(); // Remove login from back stack to prevent confusing navigation
        });

        // FORGOT PASSWORD LINK: Navigate to ForgotPasswordActivity
        tvForgotPassword.setOnClickListener(v -> {
            Intent intent = new Intent(LoginActivity.this, ForgotPasswordActivity.class);
            String email = etEmail.getText() != null ? etEmail.getText().toString().trim() : "";
            if (!TextUtils.isEmpty(email)) {
                intent.putExtra(ForgotPasswordActivity.EXTRA_EMAIL, email);
            }
            startActivity(intent);
        });
    }

    // =========================================================================
    // Login Logic
    // =========================================================================

    /**
     * Validates the email and password fields, then calls Firebase Auth
     * to sign in the user. On success, reads the user's role from the
     * Realtime Database and routes them accordingly.
     */
    private void attemptLogin() {
        if (!NetworkUtils.isOnline(this)) {
            Toast.makeText(this, R.string.error_offline, Toast.LENGTH_SHORT).show();
            return;
        }

        // Clear any previous error states
        tilEmail.setError(null);
        tilPassword.setError(null);

        // Read input values
        String email    = etEmail.getText().toString().trim();
        String password = etPassword.getText().toString().trim();

        // ---- INPUT VALIDATION ----

        // Check: Email must not be empty
        if (TextUtils.isEmpty(email)) {
            tilEmail.setError(getString(R.string.error_empty_email));
            Toast.makeText(this, R.string.error_empty_email, Toast.LENGTH_SHORT).show();
            etEmail.requestFocus();
            return;
        }

        // Check: Email must be a valid format (strict validation)
        if (!EmailValidator.isValidEmail(email)) {
            tilEmail.setError(getString(R.string.error_invalid_email));
            Toast.makeText(this, R.string.error_invalid_email, Toast.LENGTH_SHORT).show();
            etEmail.requestFocus();
            return;
        }

        // Check: Password must not be empty
        if (TextUtils.isEmpty(password)) {
            tilPassword.setError(getString(R.string.error_empty_password));
            Toast.makeText(this, R.string.error_empty_password, Toast.LENGTH_SHORT).show();
            etPassword.requestFocus();
            return;
        }

        // ---- FIREBASE SIGN-IN ----
        showLoading(true);

        mAuth.signInWithEmailAndPassword(email, password)
            .addOnCompleteListener(this, task -> {
                if (task.isSuccessful()) {
                    FirebaseUser user = mAuth.getCurrentUser();
                    if (user != null) {
                        // Reload user state to get latest emailVerified status from server
                        user.reload().addOnCompleteListener(reloadTask -> {
                            if (!user.isEmailVerified()) {
                                showLoading(false);
                                showUnverifiedEmailDialog(user, email);
                                return;
                            }
                            // Email is verified — sync to DB and proceed
                            mDatabase.child("users").child(user.getUid()).child("emailVerified").setValue(true);
                            showLoading(false);
                            Toast.makeText(this, R.string.login_success, Toast.LENGTH_SHORT).show();
                            routeUserByRole(user.getUid());
                        });
                    }
                } else {
                    // Sign-in failed — show inline error under password field + friendly Toast
                    showLoading(false);
                    String friendlyMsg = FirebaseErrorParser.getFriendlyErrorMessage(task.getException(), this);
                    tilPassword.setError(getString(R.string.error_login_failed_password));
                    etPassword.requestFocus();
                    Toast.makeText(this, friendlyMsg, Toast.LENGTH_LONG).show();
                }
            });
    }

    // =========================================================================
    // Role-Based Routing
    // =========================================================================

    /**
     * Reads the user's role from Firebase Realtime Database at /users/{uid}/role
     * and navigates to the correct dashboard activity.
     *
     * Database structure:
     *   users/
     *     {uid}/
     *       email: "user@example.com"
     *       role:  "teacher" | "student"
     *
     * @param uid The Firebase UID of the authenticated user
     */
    private void showUnverifiedEmailDialog(FirebaseUser user, String email) {
        new AlertDialog.Builder(this)
            .setTitle(R.string.dialog_email_unverified_title)
            .setMessage(getString(R.string.dialog_email_unverified_msg, email))
            .setPositiveButton(R.string.btn_resend_verification, (dialog, which) -> {
                if (user != null) {
                    user.sendEmailVerification()
                        .addOnCompleteListener(sendTask -> {
                            mAuth.signOut();
                            if (sendTask.isSuccessful()) {
                                Toast.makeText(LoginActivity.this, R.string.verification_email_resent, Toast.LENGTH_LONG).show();
                            } else {
                                String err = sendTask.getException() != null ? sendTask.getException().getMessage() : "Unknown error";
                                Toast.makeText(LoginActivity.this, getString(R.string.verification_email_resend_failed, err), Toast.LENGTH_LONG).show();
                            }
                        });
                } else {
                    mAuth.signOut();
                }
            })
            .setNegativeButton(R.string.btn_ok, (dialog, which) -> {
                mAuth.signOut();
            })
            .setCancelable(false)
            .show();
    }

    private void routeUserByRole(String uid) {
        mDatabase.child("users").child(uid).child("role")
            .addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    showLoading(false);

                    String role = snapshot.getValue(String.class);

                    if (role == null) {
                        // Edge case: user exists in Auth but has no role in DB
                        Toast.makeText(LoginActivity.this,
                                R.string.error_role_not_found,
                                Toast.LENGTH_LONG).show();
                        return;
                    }

                    SharedPreferences invitePrefs = getSharedPreferences("VRClassroomInvitePrefs", MODE_PRIVATE);
                    String pendingInviteCode = invitePrefs.getString("pending_invite_code", null);
                    if (!TextUtils.isEmpty(pendingInviteCode)) {
                        invitePrefs.edit().remove("pending_invite_code").apply();
                    }

                    Intent intent;
                    if ("teacher".equals(role)) {
                        // Route to the Teacher Dashboard
                        intent = new Intent(LoginActivity.this,
                                            TeacherDashboardActivity.class);
                    } else {
                        // Route to the Student Home (default for "student" role)
                        intent = new Intent(LoginActivity.this,
                                            StudentHomeActivity.class);
                        if (!TextUtils.isEmpty(pendingInviteCode)) {
                            intent.putExtra("inviteCode", pendingInviteCode);
                        }
                    }

                    // Clear the back stack so the user can't press Back to
                    // return to the login screen after signing in
                    intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                  | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(intent);
                    finish();
                }

                @Override
                public void onCancelled(@NonNull DatabaseError error) {
                    showLoading(false);
                    Toast.makeText(LoginActivity.this,
                            getString(R.string.login_failed, error.getMessage()),
                            Toast.LENGTH_LONG).show();
                }
            });
    }

    // =========================================================================
    // UI Helpers
    // =========================================================================

    /**
     * Toggles the loading state: shows/hides the progress bar and
     * enables/disables the login button to prevent double-taps.
     *
     * @param isLoading true to show loading state, false to restore normal state
     */
    private void showLoading(boolean isLoading) {
        progressBar.setVisibility(isLoading ? View.VISIBLE : View.GONE);
        btnLogin.setEnabled(!isLoading);
    }
}
