package com.vrclassroom.app;

// =============================================================================
// RegisterActivity.java — Firebase Authentication Registration Screen
// =============================================================================
// This activity handles new user registration via Firebase Auth.
// It collects:
//   • Email address
//   • Password (with confirmation)
//   • User role (Teacher or Student) via a RadioGroup
//
// On successful registration:
//   1. Creates the user in Firebase Authentication
//   2. Writes { email, role } to Firebase Realtime Database at /users/{uid}
//   3. Routes the user to their role-specific dashboard
//
// Part of: Identity Layer & Teacher Ecosystem (Ismail's tasks)
// =============================================================================

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.TextUtils;
import android.util.Patterns;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.util.HashMap;
import java.util.Map;

public class RegisterActivity extends AppCompatActivity {

    // =========================================================================
    // Fields — Firebase instances and UI references
    // =========================================================================

    /** Firebase Auth instance — creates new user accounts */
    private FirebaseAuth mAuth;

    /** Firebase Realtime Database reference — stores user profile data */
    private DatabaseReference mDatabase;

    // UI elements
    private TextInputLayout tilFullName, tilEmail, tilPassword, tilConfirmPassword, tilStudentId;
    private TextInputEditText etFullName, etEmail, etPassword, etConfirmPassword, etStudentId;
    private RadioGroup rgRole;
    private MaterialButton btnRegister;
    private ProgressBar progressBar;
    private TextView tvLoginLink;
    private static final int MAX_NAME_LENGTH = 25;

    // =========================================================================
    // Lifecycle
    // =========================================================================

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);

        // Initialize Firebase
        mAuth = FirebaseAuth.getInstance();
        mDatabase = FirebaseDatabase.getInstance().getReference();

        // Bind UI elements
        initViews();

        // Set up click listeners
        setupClickListeners();
    }

    // =========================================================================
    // View Initialization
    // =========================================================================

    /**
     * Binds all UI elements from the XML layout to Java fields.
     */
    private void initViews() {
        tilFullName         = findViewById(R.id.tilFullName);
        tilEmail            = findViewById(R.id.tilEmail);
        tilPassword         = findViewById(R.id.tilPassword);
        tilConfirmPassword  = findViewById(R.id.tilConfirmPassword);
        etFullName          = findViewById(R.id.etFullName);
        etEmail             = findViewById(R.id.etEmail);
        etPassword          = findViewById(R.id.etPassword);
        etConfirmPassword   = findViewById(R.id.etConfirmPassword);
        tilStudentId        = findViewById(R.id.tilStudentId);
        etStudentId         = findViewById(R.id.etStudentId);
        rgRole              = findViewById(R.id.rgRole);
        btnRegister         = findViewById(R.id.btnRegister);
        progressBar         = findViewById(R.id.progressBar);
        tvLoginLink         = findViewById(R.id.tvLoginLink);
    }

    // =========================================================================
    // Click Listeners
    // =========================================================================

    /**
     * Wires up the Register button and the Login navigation link.
     */
    private void setupClickListeners() {

        // REGISTER BUTTON: Validate all inputs, then create the account
        btnRegister.setOnClickListener(v -> attemptRegistration());

        // STUDENT ID FIELD: shown only while the Student role is selected
        rgRole.setOnCheckedChangeListener((group, checkedId) -> updateStudentIdVisibility());
        updateStudentIdVisibility();

        // LOGIN LINK: Navigate back to LoginActivity
        tvLoginLink.setOnClickListener(v -> {
            startActivity(new Intent(RegisterActivity.this, LoginActivity.class));
            finish();
        });
    }

    // =========================================================================
    // Registration Logic
    // =========================================================================

    /**
     * Validates all input fields (full name, email, password, confirm password, role),
     * then creates a new user via Firebase Auth. On success, writes the
     * user's profile (full name + email + role) to the Realtime Database.
     */
    private void attemptRegistration() {
        if (!NetworkUtils.isOnline(this)) {
            Toast.makeText(this, R.string.error_offline, Toast.LENGTH_SHORT).show();
            return;
        }

        // Clear any previous error states
        tilFullName.setError(null);
        tilEmail.setError(null);
        tilPassword.setError(null);
        tilConfirmPassword.setError(null);
        tilStudentId.setError(null);

        // Read input values
        String fullName         = etFullName.getText().toString().trim();
        String email            = etEmail.getText().toString().trim();
        String password         = etPassword.getText().toString().trim();
        String confirmPassword  = etConfirmPassword.getText().toString().trim();

        // ---- INPUT VALIDATION ----

        // 1. Full name must not be empty
        if (TextUtils.isEmpty(fullName)) {
            tilFullName.setError(getString(R.string.error_empty_full_name));
            Toast.makeText(this, R.string.error_empty_full_name, Toast.LENGTH_SHORT).show();
            etFullName.requestFocus();
            return;
        }

        // 1.5. Full name must only contain alphabets and spaces
        if (!fullName.matches("^[a-zA-Z\\s]+$")) {
            tilFullName.setError(getString(R.string.error_name_letters_only));
            Toast.makeText(this, R.string.error_name_letters_only, Toast.LENGTH_SHORT).show();
            etFullName.requestFocus();
            return;
        }

        if (fullName.length() > MAX_NAME_LENGTH) {
            tilFullName.setError(getString(R.string.error_name_too_long));
            Toast.makeText(this, R.string.error_name_too_long, Toast.LENGTH_SHORT).show();
            etFullName.requestFocus();
            return;
        }

        // 2. Email must not be empty
        if (TextUtils.isEmpty(email)) {
            tilEmail.setError(getString(R.string.error_empty_email));
            Toast.makeText(this, R.string.error_empty_email, Toast.LENGTH_SHORT).show();
            etEmail.requestFocus();
            return;
        }

        // 3. Email must be a valid format
        if (!EmailValidator.isValidEmailFormat(email)) {
            tilEmail.setError(getString(R.string.error_invalid_email));
            Toast.makeText(this, R.string.error_invalid_email, Toast.LENGTH_SHORT).show();
            etEmail.requestFocus();
            return;
        }

        // 3.5. Email must be from an allowed provider or educational institution
        if (!EmailValidator.isAllowedDomain(email)) {
            tilEmail.setError(getString(R.string.error_unsupported_domain));
            Toast.makeText(this, R.string.error_unsupported_domain, Toast.LENGTH_SHORT).show();
            etEmail.requestFocus();
            return;
        }

        // 4. Password must not be empty
        if (TextUtils.isEmpty(password)) {
            tilPassword.setError(getString(R.string.error_empty_password));
            Toast.makeText(this, R.string.error_empty_password, Toast.LENGTH_SHORT).show();
            etPassword.requestFocus();
            return;
        }

        // 5. Password must be at least 6 characters (Firebase minimum)
        if (password.length() < 6) {
            tilPassword.setError(getString(R.string.error_password_short));
            Toast.makeText(this, R.string.error_password_short, Toast.LENGTH_SHORT).show();
            etPassword.requestFocus();
            return;
        }

        if (!password.matches(".*[A-Za-z].*") || !password.matches(".*\\d.*")) {
            tilPassword.setError(getString(R.string.error_password_alpha_number));
            Toast.makeText(this, R.string.error_password_alpha_number, Toast.LENGTH_SHORT).show();
            etPassword.requestFocus();
            return;
        }

        // 6. Confirm password must match
        if (!password.equals(confirmPassword)) {
            tilConfirmPassword.setError(getString(R.string.error_password_mismatch));
            Toast.makeText(this, R.string.error_password_mismatch, Toast.LENGTH_SHORT).show();
            etConfirmPassword.requestFocus();
            return;
        }

        // 7. A role must be selected
        int selectedRoleId = rgRole.getCheckedRadioButtonId();
        if (selectedRoleId == -1) {
            // No radio button is selected
            Toast.makeText(this, R.string.error_no_role_selected, Toast.LENGTH_SHORT).show();
            return;
        }

        // Determine the role string from the selected RadioButton
        // "teacher" or "student" — stored in lowercase for consistent DB queries
        RadioButton selectedRadioButton = findViewById(selectedRoleId);
        final String role = selectedRadioButton.getId() == R.id.rbTeacher
                ? "teacher"
                : "student";

        // 8. Students must give a valid student ID / roll number (letters, digits, hyphens,
        //    1 to 64 characters). Teachers do not see the field and store no ID here.
        final String studentId;
        if ("student".equals(role)) {
            String typedId = etStudentId.getText() != null ? etStudentId.getText().toString() : "";
            if (StudentIdentifier.trimmed(typedId).isEmpty()) {
                tilStudentId.setError(getString(R.string.error_empty_student_id));
                Toast.makeText(this, R.string.error_empty_student_id, Toast.LENGTH_SHORT).show();
                etStudentId.requestFocus();
                return;
            }
            if (!StudentIdentifier.KIND_STUDENT_ID.equals(StudentIdentifier.classify(typedId).kind)) {
                tilStudentId.setError(getString(R.string.error_invalid_student_id));
                Toast.makeText(this, R.string.error_invalid_student_id, Toast.LENGTH_SHORT).show();
                etStudentId.requestFocus();
                return;
            }
            studentId = typedId;
        } else {
            studentId = null;
        }

        // ---- FIREBASE ACCOUNT CREATION ----
        showLoading(true);

        mAuth.createUserWithEmailAndPassword(email, password)
            .addOnCompleteListener(this, task -> {
                if (task.isSuccessful()) {
                    // Account created in Firebase Auth — now save profile to DB
                    FirebaseUser user = mAuth.getCurrentUser();
                    if (user != null) {
                        UserProfileChangeRequest profileUpdates = new UserProfileChangeRequest.Builder()
                            .setDisplayName(fullName)
                            .build();
                        user.updateProfile(profileUpdates)
                            .addOnCompleteListener(profileTask -> {
                                user.sendEmailVerification();
                                saveUserToDatabase(user.getUid(), fullName, email, role, studentId);
                            });
                    }
                } else {
                    // Registration failed — show inline field error + friendly Toast
                    showLoading(false);
                    String friendlyMsg = FirebaseErrorParser.getFriendlyErrorMessage(task.getException(), this);
                    if (friendlyMsg.toLowerCase().contains("email")) {
                        tilEmail.setError(friendlyMsg);
                        etEmail.requestFocus();
                    } else {
                        tilPassword.setError(getString(R.string.error_register_failed_password));
                        etPassword.requestFocus();
                    }
                    Toast.makeText(this, friendlyMsg, Toast.LENGTH_LONG).show();
                }
            });
    }

    // =========================================================================
    // Database Write — User Profile
    // =========================================================================

    /**
     * Writes the new user's profile to Firebase Realtime Database.
     *
     * Database structure created:
     *   users/
     *     {uid}/
     *       fullName: "Jane Doe"
     *       email: "user@example.com"
     *       role:  "teacher" | "student"
     *       universityId:    "21-CS-001"   (students only, as typed)
     *       universityIdKey: "21-cs-001"   (students only, lowercase, used for lookup)
     *
     * @param uid       The Firebase UID assigned to the new user
     * @param fullName  The user's full name
     * @param email     The user's email address
     * @param role      The selected role ("teacher" or "student")
     * @param studentId The student ID / roll number as typed; null for teachers
     */
    private void saveUserToDatabase(String uid, String fullName, String email, String role,
                                    String studentId) {
        // Build the user profile as a Map (lightweight, no model class needed)
        Map<String, Object> userProfile = new HashMap<>();
        userProfile.put("fullName", fullName);
        userProfile.put("displayName", fullName);
        userProfile.put("email", email);
        userProfile.put("role", role);
        userProfile.put("emailVerified", false);
        if (studentId != null) {
            userProfile.putAll(StudentIdentifier.profileFields(studentId));
        }

        // Write to /users/{uid}
        mDatabase.child("users").child(uid).setValue(userProfile)
            .addOnCompleteListener(task -> {
                showLoading(false);

                if (task.isSuccessful()) {
                    // Sign out so unverified user cannot bypass verification
                    mAuth.signOut();
                    showVerificationSentDialog(email);
                } else {
                    // DB write failed (rare) — user is still authenticated,
                    // but their role wasn't saved. Show error.
                    String errorMsg = task.getException() != null
                            ? task.getException().getMessage()
                            : "Unknown error";
                    Toast.makeText(this,
                            getString(R.string.register_failed, errorMsg),
                            Toast.LENGTH_LONG).show();
                }
            });
    }

    private void showVerificationSentDialog(String email) {
        new AlertDialog.Builder(this)
            .setTitle(R.string.dialog_email_verification_title)
            .setMessage(getString(R.string.dialog_email_verification_msg, email))
            .setPositiveButton(R.string.btn_go_to_login, (dialog, which) -> {
                Intent intent = new Intent(RegisterActivity.this, LoginActivity.class);
                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(intent);
                finish();
            })
            .setCancelable(false)
            .show();
    }

    // =========================================================================
    // Navigation
    // =========================================================================

    /**
     * Routes the newly registered user to the correct dashboard based on
     * their selected role.
     *
     * @param role "teacher" or "student"
     */
    private void navigateToDashboard(String role) {
        Intent intent;
        if ("teacher".equals(role)) {
            intent = new Intent(this, TeacherDashboardActivity.class);
        } else {
            intent = new Intent(this, StudentHomeActivity.class);
        }

        // Clear back stack — user shouldn't navigate back to registration
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                      | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    // =========================================================================
    // UI Helpers
    // =========================================================================

    /**
     * Toggles the loading state: shows/hides the progress bar and
     * enables/disables the register button to prevent double-taps.
     *
     * @param isLoading true to show loading, false to restore normal state
     */
    private void updateStudentIdVisibility() {
        boolean student = rgRole.getCheckedRadioButtonId() == R.id.rbStudent;
        tilStudentId.setVisibility(student ? View.VISIBLE : View.GONE);
        if (!student) {
            tilStudentId.setError(null);
        }
    }

    private void showLoading(boolean isLoading) {
        progressBar.setVisibility(isLoading ? View.VISIBLE : View.GONE);
        btnRegister.setEnabled(!isLoading);
    }
}
