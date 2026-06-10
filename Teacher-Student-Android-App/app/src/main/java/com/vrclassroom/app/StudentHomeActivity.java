package com.vrclassroom.app;

import android.content.Intent;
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

public class StudentHomeActivity extends AppCompatActivity {

    private FirebaseAuth mAuth;
    private DatabaseReference mDatabase;

    private TextView tvWelcome;
    private TextView tvConnectedLabel;
    private TextView tvConnectedTeacher;
    private TextInputLayout tilRoomCode;
    private TextInputEditText etRoomCode;
    private MaterialButton btnVerifyCode;
    private MaterialButton btnEnterVrClassroom;
    private MaterialButton btnEditProfile;
    private MaterialButton btnLogout;
    private ProgressBar progressBar;

    private String currentRoomCode;
    private String currentTeacherName;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_student_home);

        mAuth = FirebaseAuth.getInstance();
        mDatabase = FirebaseDatabase.getInstance().getReference();

        initViews();
        setupClickListeners();
        loadWelcomeMessage();
    }

    private void initViews() {
        tvWelcome = findViewById(R.id.tvWelcome);
        tvConnectedLabel = findViewById(R.id.tvConnectedLabel);
        tvConnectedTeacher = findViewById(R.id.tvConnectedTeacher);
        tilRoomCode = findViewById(R.id.tilRoomCode);
        etRoomCode = findViewById(R.id.etRoomCode);
        btnVerifyCode = findViewById(R.id.btnVerifyCode);
        btnEnterVrClassroom = findViewById(R.id.btnEnterVrClassroom);
        btnEditProfile = findViewById(R.id.btnEditProfile);
        btnLogout = findViewById(R.id.btnLogout);
        progressBar = findViewById(R.id.progressBar);

        btnEnterVrClassroom.setEnabled(false);
        btnVerifyCode.setEnabled(true);
        tvConnectedLabel.setVisibility(View.GONE);
        tvConnectedTeacher.setVisibility(View.GONE);
    }

    private void setupClickListeners() {
        btnVerifyCode.setOnClickListener(v -> verifyRoomCode());
        btnEnterVrClassroom.setOnClickListener(v -> enterVrClassroom());
        btnEditProfile.setOnClickListener(v -> startActivity(new Intent(StudentHomeActivity.this, ProfileEditActivity.class)));
        btnLogout.setOnClickListener(v -> {
            mAuth.signOut();
            Intent intent = new Intent(StudentHomeActivity.this, LoginActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
        });
    }

    private void loadWelcomeMessage() {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser != null) {
            String displayName = currentUser.getDisplayName();
            String welcomeName = !TextUtils.isEmpty(displayName) ? displayName : currentUser.getEmail();
            tvWelcome.setText(getString(R.string.student_home_welcome) + "\n" + welcomeName);
        }
    }

    private void verifyRoomCode() {
        tilRoomCode.setError(null);
        String roomCode = etRoomCode.getText() != null ? etRoomCode.getText().toString().trim() : "";

        if (TextUtils.isEmpty(roomCode) || roomCode.length() != 6) {
            tilRoomCode.setError(getString(R.string.error_invalid_room_code));
            etRoomCode.requestFocus();
            return;
        }

        showLoading(true);

        mDatabase.child("sessions").child(roomCode)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (!snapshot.exists()) {
                            showLoading(false);
                            tvConnectedLabel.setVisibility(View.GONE);
                            tvConnectedTeacher.setVisibility(View.GONE);
                            btnEnterVrClassroom.setEnabled(false);
                            Toast.makeText(StudentHomeActivity.this, R.string.error_room_not_found, Toast.LENGTH_SHORT).show();
                            return;
                        }

                        String teacherId = snapshot.child("teacherId").getValue(String.class);
                        if (TextUtils.isEmpty(teacherId)) {
                            showLoading(false);
                            Toast.makeText(StudentHomeActivity.this, R.string.error_join_failed, Toast.LENGTH_SHORT).show();
                            return;
                        }

                        mDatabase.child("users").child(teacherId)
                                .addListenerForSingleValueEvent(new ValueEventListener() {
                                    @Override
                                    public void onDataChange(@NonNull DataSnapshot teacherSnapshot) {
                                        showLoading(false);
                                        currentRoomCode = roomCode;

                                        String teacherName = teacherSnapshot.child("fullName").getValue(String.class);
                                        if (TextUtils.isEmpty(teacherName)) {
                                            teacherName = teacherSnapshot.child("displayName").getValue(String.class);
                                        }
                                        if (TextUtils.isEmpty(teacherName)) {
                                            teacherName = teacherSnapshot.child("email").getValue(String.class);
                                        }
                                        if (TextUtils.isEmpty(teacherName)) {
                                            teacherName = getString(R.string.teacher_dashboard_title);
                                        }

                                        currentTeacherName = teacherName;
                                        tvConnectedLabel.setVisibility(View.VISIBLE);
                                        tvConnectedTeacher.setVisibility(View.VISIBLE);
                                        tvConnectedTeacher.setText(teacherName);
                                        btnEnterVrClassroom.setEnabled(true);
                                        Toast.makeText(StudentHomeActivity.this, "Room code verified", Toast.LENGTH_SHORT).show();
                                    }

                                    @Override
                                    public void onCancelled(@NonNull DatabaseError error) {
                                        showLoading(false);
                                        Toast.makeText(StudentHomeActivity.this,
                                                getString(R.string.error_db),
                                                Toast.LENGTH_SHORT).show();
                                    }
                                });
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        showLoading(false);
                        Toast.makeText(StudentHomeActivity.this,
                                getString(R.string.error_db),
                                Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void enterVrClassroom() {
        if (TextUtils.isEmpty(currentRoomCode)) {
            Toast.makeText(this, R.string.error_invalid_room_code, Toast.LENGTH_SHORT).show();
            return;
        }

        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) {
            Toast.makeText(this, R.string.error_not_authenticated, Toast.LENGTH_SHORT).show();
            return;
        }

        Intent launchIntent = UnityBridge.createLaunchIntent(this, currentRoomCode, currentUser.getUid());
        if (launchIntent != null) {
            launchIntent.putExtra("CONNECTED_TEACHER", currentTeacherName != null ? currentTeacherName : "");
            startActivity(launchIntent);
        } else {
            Toast.makeText(this, R.string.error_unity_app_not_installed, Toast.LENGTH_LONG).show();
        }
    }

    private void showLoading(boolean isLoading) {
        progressBar.setVisibility(isLoading ? ProgressBar.VISIBLE : ProgressBar.GONE);
        btnVerifyCode.setEnabled(!isLoading);
        if (!TextUtils.isEmpty(currentRoomCode)) {
            btnEnterVrClassroom.setEnabled(!isLoading);
        }
    }
}
