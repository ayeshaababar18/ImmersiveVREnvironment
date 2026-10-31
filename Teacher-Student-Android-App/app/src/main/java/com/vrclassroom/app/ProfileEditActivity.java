package com.vrclassroom.app;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.ImageView;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.HashMap;
import java.util.Map;

public class ProfileEditActivity extends AppCompatActivity {

    private static final String DEFAULT_DEPARTMENT = "Select Department";
    private static final String DEFAULT_AVATAR = "Select Avatar";
    private static final int MAX_DISPLAY_NAME_LENGTH = 25;

    private FirebaseAuth mAuth;
    private DatabaseReference mDatabase;
    private String currentUid;

    private Chip chipEmail;
    private Chip chipRole;
    private View cardAvatarPlaceholder;
    private ImageView ivProfileAvatarPlaceholder;
    private TextView tvProfileUid;
    private TextInputLayout tilFullName;
    private TextInputLayout tilRegistrationId;
    private TextInputLayout tilDepartment;
    private TextInputLayout tilAvatar;
    private TextInputEditText etFullName;
    private TextInputEditText etRegistrationId;
    private AutoCompleteTextView actDepartment;
    private AutoCompleteTextView actAvatar;
    private MaterialButton btnSaveProfile;
    private ProgressBar progressBar;
    private boolean isTeacherProfile = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile_edit);

        mAuth = FirebaseAuth.getInstance();
        mDatabase = FirebaseDatabase.getInstance().getReference();

        // Initialise the form before checking authentication so validation and
        // accessibility state are always well-defined during lifecycle changes.
        initViews();
        setupDropdowns();
        setupClickListeners();

        FirebaseUser user = mAuth.getCurrentUser();
        if (user == null) {
            finish();
            return;
        }
        currentUid = user.getUid();
        loadProfileData();
    }

    private void initViews() {
        android.widget.ImageButton btnBackProfileEdit = findViewById(R.id.btnBackProfileEdit);
        if (btnBackProfileEdit != null) {
            btnBackProfileEdit.setOnClickListener(v -> finish());
        }
        chipEmail = findViewById(R.id.chipEmail);
        chipRole = findViewById(R.id.chipRole);
        cardAvatarPlaceholder = findViewById(R.id.cardAvatarPlaceholder);
        ivProfileAvatarPlaceholder = findViewById(R.id.ivProfileAvatarPlaceholder);
        tvProfileUid = findViewById(R.id.tvProfileUid);
        tilFullName = findViewById(R.id.tilFullName);
        tilRegistrationId = findViewById(R.id.tilRegistrationId);
        tilDepartment = findViewById(R.id.tilDepartment);
        tilAvatar = findViewById(R.id.tilAvatar);
        etFullName = findViewById(R.id.etFullName);
        etRegistrationId = findViewById(R.id.etRegistrationId);
        actDepartment = findViewById(R.id.actDepartment);
        actAvatar = findViewById(R.id.actAvatar);
        btnSaveProfile = findViewById(R.id.btnSaveProfile);
        progressBar = findViewById(R.id.progressBar);
    }

    private void setupDropdowns() {
        ArrayAdapter<CharSequence> departmentAdapter = ArrayAdapter.createFromResource(
                this,
                R.array.profile_departments,
                android.R.layout.simple_list_item_1
        );
        actDepartment.setAdapter(departmentAdapter);

        ArrayAdapter<CharSequence> avatarAdapter = ArrayAdapter.createFromResource(
                this,
                R.array.profile_avatar_options,
                android.R.layout.simple_list_item_1
        );
        actAvatar.setAdapter(avatarAdapter);
    }

    private void setupClickListeners() {
        btnSaveProfile.setOnClickListener(v -> saveProfileData());
        actAvatar.setOnItemClickListener((parent, view, position, id) ->
                updateAvatarPreview(String.valueOf(parent.getItemAtPosition(position))));
    }

    private void loadProfileData() {
        // Keep the form interactive while Firebase hydrates it. A slow/offline
        // profile read must not prevent local validation or trap the user on a
        // permanently disabled form.
        progressBar.setVisibility(View.VISIBLE);

        mDatabase.child("users").child(currentUid)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        showLoading(false);
                        if (!snapshot.exists()) {
                            return;
                        }

                        String email = snapshot.child("email").getValue(String.class);
                        String role = snapshot.child("role").getValue(String.class);
                        isTeacherProfile = "teacher".equalsIgnoreCase(role);
                        String fullName = snapshot.child("fullName").getValue(String.class);
                        String registrationId = snapshot.child("universityId").getValue(String.class);
                        String department = snapshot.child("department").getValue(String.class);
                        String avatarId = snapshot.child("avatarId").getValue(String.class);

                        FirebaseUser user = mAuth.getCurrentUser();
                        if (TextUtils.isEmpty(fullName) && user != null) {
                            fullName = user.getDisplayName();
                        }

                        chipEmail.setText(email != null ? email : "Email");
                        chipRole.setText(role != null ? role.toUpperCase() : "ACCOUNT ROLE");
                        applyRoleUi();
                        tvProfileUid.setText(currentUid);
                        etFullName.setText(fullName != null ? fullName : "");
                        etRegistrationId.setText(registrationId != null ? registrationId : "");
                        actDepartment.setText(!TextUtils.isEmpty(department) ? department : DEFAULT_DEPARTMENT, false);
                        if (!isTeacherProfile) {
                            actAvatar.setText(!TextUtils.isEmpty(avatarId) ? avatarId : DEFAULT_AVATAR, false);
                            updateAvatarPreview(!TextUtils.isEmpty(avatarId) ? avatarId : DEFAULT_AVATAR);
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
        tilFullName.setError(null);
        tilRegistrationId.setError(null);
        tilDepartment.setError(null);
        tilAvatar.setError(null);

        String fullName = etFullName.getText() != null ? sanitizeDisplayName(etFullName.getText().toString()) : "";
        String registrationId = etRegistrationId.getText() != null ? etRegistrationId.getText().toString().trim() : "";
        String department = actDepartment.getText() != null ? actDepartment.getText().toString().trim() : "";
        String avatarId = actAvatar.getText() != null ? actAvatar.getText().toString().trim() : "";

        if (TextUtils.isEmpty(fullName)) {
            tilFullName.setError(getString(R.string.error_empty_display_name));
            Toast.makeText(this, R.string.error_empty_display_name, Toast.LENGTH_SHORT).show();
            etFullName.requestFocus();
            return;
        }

        if (fullName.length() > MAX_DISPLAY_NAME_LENGTH) {
            tilFullName.setError(getString(R.string.error_name_too_long));
            Toast.makeText(this, R.string.error_name_too_long, Toast.LENGTH_SHORT).show();
            etFullName.requestFocus();
            return;
        }

        if (!fullName.matches("^[a-zA-Z\\s]+$")) {
            tilFullName.setError(getString(R.string.error_name_letters_only));
            Toast.makeText(this, R.string.error_name_letters_only, Toast.LENGTH_SHORT).show();
            etFullName.requestFocus();
            return;
        }

        if (TextUtils.isEmpty(registrationId)) {
            tilRegistrationId.setError(getString(R.string.error_empty_registration_id));
            Toast.makeText(this, R.string.error_empty_registration_id, Toast.LENGTH_SHORT).show();
            etRegistrationId.requestFocus();
            return;
        }

        if (TextUtils.isEmpty(department) || DEFAULT_DEPARTMENT.equals(department)) {
            tilDepartment.setError(getString(R.string.error_empty_department));
            Toast.makeText(this, R.string.error_empty_department, Toast.LENGTH_SHORT).show();
            actDepartment.requestFocus();
            return;
        }

        if (!isTeacherProfile && (TextUtils.isEmpty(avatarId) || DEFAULT_AVATAR.equals(avatarId))) {
            tilAvatar.setError(getString(R.string.error_empty_avatar));
            Toast.makeText(this, R.string.error_empty_avatar, Toast.LENGTH_SHORT).show();
            actAvatar.requestFocus();
            return;
        }

        // Field validation should work even while offline; only the Firebase write
        // requires connectivity.
        if (!NetworkUtils.isOnline(this)) {
            Toast.makeText(this, R.string.error_offline, Toast.LENGTH_SHORT).show();
            return;
        }

        showLoading(true);

        FirebaseUser user = mAuth.getCurrentUser();
        if (user == null) {
            showLoading(false);
            return;
        }

        Map<String, Object> updates = new HashMap<>();
        updates.put("fullName", fullName);
        updates.put("displayName", fullName);
        updates.put("universityId", registrationId);
        updates.put("department", department);
        if (!isTeacherProfile) {
            updates.put("avatarId", avatarId);
        }

        UserProfileChangeRequest profileUpdates = new UserProfileChangeRequest.Builder()
                .setDisplayName(fullName)
                .build();

        user.updateProfile(profileUpdates)
                .addOnCompleteListener(profileTask -> mDatabase.child("users").child(currentUid)
                        .updateChildren(updates)
                        .addOnCompleteListener(task -> {
                            showLoading(false);
                            if (task.isSuccessful()) {
                                Toast.makeText(this, R.string.profile_save_success, Toast.LENGTH_SHORT).show();
                                finish();
                            } else {
                                String errorMsg = task.getException() != null
                                        ? task.getException().getMessage()
                                        : "Unknown error";
                                Toast.makeText(this,
                                        getString(R.string.profile_save_failed, errorMsg),
                                        Toast.LENGTH_LONG).show();
                            }
                        }));
    }

    private void showLoading(boolean isLoading) {
        progressBar.setVisibility(isLoading ? View.VISIBLE : View.GONE);
        btnSaveProfile.setEnabled(!isLoading);
        etFullName.setEnabled(!isLoading);
        etRegistrationId.setEnabled(!isLoading);
        actDepartment.setEnabled(!isLoading);
        actAvatar.setEnabled(!isLoading);
    }

    private void applyRoleUi() {
        int teacherAvatarVisibility = isTeacherProfile ? View.GONE : View.VISIBLE;
        if (cardAvatarPlaceholder != null) {
            cardAvatarPlaceholder.setVisibility(teacherAvatarVisibility);
        }
        if (tilAvatar != null) {
            tilAvatar.setVisibility(teacherAvatarVisibility);
        }
    }

    private String sanitizeDisplayName(String value) {
        return value == null ? "" : value.trim().replace("<", "").replace(">", "");
    }

    private void updateAvatarPreview(String avatarId) {
        if (ivProfileAvatarPlaceholder == null) return;

        int iconRes = android.R.drawable.sym_def_app_icon;
        if ("Avatar Alpha".equals(avatarId)) {
            iconRes = android.R.drawable.ic_menu_myplaces;
        } else if ("Avatar Beta".equals(avatarId)) {
            iconRes = android.R.drawable.ic_menu_compass;
        } else if ("Avatar Gamma".equals(avatarId)) {
            iconRes = android.R.drawable.ic_menu_gallery;
        } else if ("Avatar Delta".equals(avatarId)) {
            iconRes = android.R.drawable.ic_menu_manage;
        }
        ivProfileAvatarPlaceholder.setImageResource(iconRes);
    }
}
