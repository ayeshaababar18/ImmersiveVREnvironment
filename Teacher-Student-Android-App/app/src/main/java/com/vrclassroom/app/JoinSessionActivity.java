package com.vrclassroom.app;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.TextUtils;
import android.widget.EditText;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.HashMap;
import java.util.Map;

public class JoinSessionActivity extends AppCompatActivity {

    private static final int DEFAULT_MAX_PARTICIPANTS = 30;
    private static final long KICK_COOLDOWN_MS = 300000L;
    private static final String PREFS_NAME = "vr_classroom_session";
    private static final String PREF_ROOM_CODE = "last_room_code";

    private EditText etRoomCode;
    private MaterialButton btnJoin;

    private FirebaseAuth mAuth;
    private DatabaseReference mDatabase;
    private DatabaseReference sessionRef;
    private ValueEventListener isMutedListener;
    private DatabaseReference rejoinRequestRef;
    private ValueEventListener rejoinRequestListener;
    private AlertDialog rejoinWaitingDialog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_join_session);

        etRoomCode = findViewById(R.id.etRoomCode);
        btnJoin = findViewById(R.id.btnJoin);
        // 9.3, 9.4: uppercase ASCII letters, at most 6 characters. setFilters replaces the filter that
        // android:maxLength creates, so the length filter is added explicitly.
        etRoomCode.setFilters(new InputFilter[] {
                new JoinCodeInputFilter(), new InputFilter.LengthFilter(JoinCodeValidator.LENGTH) });

        mAuth = FirebaseAuth.getInstance();
        mDatabase = FirebaseDatabase.getInstance().getReference();

        btnJoin.setOnClickListener(v -> attemptJoin());
    }

    private void attemptJoin() {
        // 9.5, 9.9 to 9.12: validate before any database call. On failure the typed text is kept and
        // the field gets focus back. Only the canonical code (r.code) is used from here on.
        JoinCodeValidator.Result r = JoinCodeValidator.validate(etRoomCode.getText().toString());
        if (!r.ok) {
            String message = getString(JoinCodeValidator.messageResId(r.reason));
            etRoomCode.setError(message);
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
            etRoomCode.requestFocus();
            return;
        }
        final String code = r.code;

        mDatabase.child("sessions").child(code).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists()) {
                    Toast.makeText(JoinSessionActivity.this, R.string.error_room_not_found, Toast.LENGTH_SHORT).show();
                    return;
                }

                FirebaseUser currentUser = mAuth.getCurrentUser();
                if (currentUser == null) {
                    Toast.makeText(JoinSessionActivity.this, R.string.error_not_authenticated, Toast.LENGTH_SHORT).show();
                    return;
                }

                String status = snapshot.child("status").getValue(String.class);
                if (!isSessionActive(status)
                        || SessionLiveness.isStale(snapshot, System.currentTimeMillis())) {
                    Toast.makeText(JoinSessionActivity.this, R.string.error_room_expired, Toast.LENGTH_SHORT).show();
                    return;
                }

                boolean needsTeacherRejoinPermission = false;
                DataSnapshot participant = snapshot.child("participants").child(currentUser.getUid());
                Boolean kicked = participant.child("kicked").getValue(Boolean.class);
                if (Boolean.TRUE.equals(kicked)) {
                    Long kickedAt = participant.child("kickedAt").getValue(Long.class);
                    Long leftAt = participant.child("leftAt").getValue(Long.class);
                    Long effectiveKickedAt = kickedAt != null ? kickedAt : leftAt;
                    if (effectiveKickedAt != null && System.currentTimeMillis() - effectiveKickedAt < KICK_COOLDOWN_MS) {
                        Toast.makeText(JoinSessionActivity.this, "You were temporarily removed from this class.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    String rejoinStatus = participant.child("rejoinStatus").getValue(String.class);
                    if (!"approved".equals(rejoinStatus)) {
                        needsTeacherRejoinPermission = true;
                    }
                }

                long participantCount = countActiveParticipants(snapshot.child("participants"));
                Integer maxParticipants = snapshot.child("maxParticipants").getValue(Integer.class);
                int max = maxParticipants != null ? maxParticipants : DEFAULT_MAX_PARTICIPANTS;
                boolean alreadyJoined = snapshot.child("participants").child(currentUser.getUid()).exists();
                if (!alreadyJoined && participantCount >= max) {
                    Toast.makeText(JoinSessionActivity.this, R.string.error_room_full, Toast.LENGTH_SHORT).show();
                    return;
                }

                final Boolean sessionMuted = snapshot.child("isMuted").getValue(Boolean.class);
                final String classId = snapshot.child("classId").getValue(String.class);
                final boolean askRejoinPermission = needsTeacherRejoinPermission;

                // Join gate (Requirements 1.11, 1.12): no participant write happens until the
                // student's enrollment in the session's class is confirmed.
                EnrollmentGate.check(classId, currentUser.getUid(), new EnrollmentGate.Callback() {
                    @Override
                    public void onResult(boolean allowed) {
                        if (!allowed) {
                            Toast.makeText(JoinSessionActivity.this,
                                    R.string.error_class_access_denied, Toast.LENGTH_LONG).show();
                            return;
                        }
                        if (askRejoinPermission) {
                            requestRejoinPermission(code, currentUser, sessionMuted);
                        } else {
                            joinAsParticipant(code, currentUser, sessionMuted);
                        }
                    }

                    @Override
                    public void onError(@NonNull Exception error) {
                        Toast.makeText(JoinSessionActivity.this, R.string.error_db, Toast.LENGTH_SHORT).show();
                    }
                });
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(JoinSessionActivity.this, R.string.error_db, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void detachRejoinListener() {
        if (rejoinRequestRef != null && rejoinRequestListener != null) {
            rejoinRequestRef.removeEventListener(rejoinRequestListener);
        }
        rejoinRequestRef = null;
        rejoinRequestListener = null;
        if (rejoinWaitingDialog != null && rejoinWaitingDialog.isShowing()) {
            rejoinWaitingDialog.dismiss();
        }
        rejoinWaitingDialog = null;
    }

    private void requestRejoinPermission(final String code, final FirebaseUser currentUser,
                                         final Boolean sessionMuted) {
        detachRejoinListener();
        final String uid = currentUser.getUid();
        mDatabase.child("users").child(uid).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot userSnapshot) {
                String name = userSnapshot.exists() ? userSnapshot.child("fullName").getValue(String.class) : null;
                if (TextUtils.isEmpty(name)) name = currentUser.getDisplayName();
                if (TextUtils.isEmpty(name)) name = currentUser.getEmail();
                if (TextUtils.isEmpty(name)) name = "Student";

                Map<String, Object> req = new HashMap<>();
                req.put("displayName", name);
                req.put("rejoinStatus", "pending");
                req.put("rejoinRequestedAt", System.currentTimeMillis());

                DatabaseReference partRef = mDatabase.child("sessions").child(code).child("participants").child(uid);
                partRef.updateChildren(req).addOnCompleteListener(task -> {
                    if (!task.isSuccessful()) {
                        Toast.makeText(JoinSessionActivity.this, R.string.error_join_failed, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (isFinishing() || isDestroyed()) return;

                    rejoinWaitingDialog = new AlertDialog.Builder(JoinSessionActivity.this)
                            .setTitle("Permission Required")
                            .setMessage("You were previously removed from this class. Waiting for the teacher to allow you to rejoin...")
                            .setCancelable(false)
                            .setNegativeButton("Cancel", (d, w) -> {
                                detachRejoinListener();
                                partRef.child("rejoinStatus").setValue(null);
                            })
                            .show();

                    rejoinRequestRef = partRef;
                    rejoinRequestListener = new ValueEventListener() {
                        @Override
                        public void onDataChange(@NonNull DataSnapshot snap) {
                            Boolean kickedNow = snap.child("kicked").getValue(Boolean.class);
                            String statusNow = snap.child("rejoinStatus").getValue(String.class);
                            if (!Boolean.TRUE.equals(kickedNow) || "approved".equals(statusNow)) {
                                detachRejoinListener();
                                Toast.makeText(JoinSessionActivity.this, "Teacher allowed you to rejoin!", Toast.LENGTH_SHORT).show();
                                joinAsParticipant(code, currentUser, sessionMuted);
                            } else if ("denied".equals(statusNow)) {
                                detachRejoinListener();
                                Toast.makeText(JoinSessionActivity.this, "Teacher does not allow you to join this class.", Toast.LENGTH_LONG).show();
                                if (!isFinishing() && !isDestroyed()) {
                                    new AlertDialog.Builder(JoinSessionActivity.this)
                                            .setTitle("Access Denied")
                                            .setMessage("Teacher does not allow you to join this class.")
                                            .setPositiveButton("OK", null)
                                            .show();
                                }
                            }
                        }

                        @Override
                        public void onCancelled(@NonNull DatabaseError error) {
                            detachRejoinListener();
                            Toast.makeText(JoinSessionActivity.this, R.string.error_db, Toast.LENGTH_SHORT).show();
                        }
                    };
                    partRef.addValueEventListener(rejoinRequestListener);
                });
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(JoinSessionActivity.this, R.string.error_db, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void joinAsParticipant(final String code, final FirebaseUser currentUser,
                                   final Boolean sessionMuted) {
                final String uid = currentUser.getUid();

                // Fetch the real name from the users database node
                mDatabase.child("users").child(uid).addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot userSnapshot) {
                        // Priority: DB fullName > Firebase Auth displayName > email
                        String name = null;
                        if (userSnapshot.exists()) {
                            name = userSnapshot.child("fullName").getValue(String.class);
                        }
                        if (TextUtils.isEmpty(name)) {
                            name = currentUser.getDisplayName();
                        }
                        if (TextUtils.isEmpty(name)) {
                            name = currentUser.getEmail();
                        }
                        if (TextUtils.isEmpty(name)) {
                            name = "Student";
                        }

                        final String joinName = name;
                        // 4.10: read the participant node as it is now, so a rejoin keeps the lock.
                        mDatabase.child("sessions").child(code).child("participants").child(uid).get()
                                .addOnCompleteListener(existingTask -> {
                        if (!existingTask.isSuccessful()) {
                            Toast.makeText(JoinSessionActivity.this, R.string.error_join_failed, Toast.LENGTH_LONG).show();
                            return;
                        }

                        Map<String, Object> participantData = new HashMap<>();
                        participantData.put("displayName", joinName);
                        participantData.put("avatarId", userSnapshot.child("avatarId").getValue(String.class));
                        participantData.put("studentMuted", false);
                        // isMuted, mutedByTeacher, raisedHand, raisedHandAt, inVR
                        participantData.putAll(MuteLock.initialFor(existingTask.getResult(), sessionMuted));
                        participantData.put("joinedAt", System.currentTimeMillis());
                        participantData.put("status", "active");
                        participantData.put("leftAt", null);
                        participantData.put("lastSeen", com.google.firebase.database.ServerValue.TIMESTAMP);
                        participantData.put("lastSeenAt", System.currentTimeMillis());

                        // Merge into the participant node instead of replacing it. The kick
                        // marker is cleared because the join gate already honoured it.
                        Map<String, Object> participantMerge = new HashMap<>(participantData);
                        participantMerge.put("kicked", null);
                        participantMerge.put("kickedAt", null);
                        participantMerge.put("rejoinStatus", null);
                        participantMerge.put("rejoinRequestedAt", null);

                        // Keep permanent attendance even when the active participant
                        // later leaves. Both records must succeed or fail together.
                        mDatabase.child("sessions").child(code).child("participants").child(uid).updateChildren(participantMerge)
                                .addOnCompleteListener(task -> {
                                    if (task.isSuccessful()) {
                                            // Admission succeeded; persist history/attendance without blocking entry.
                                            mDatabase.child("sessions").child(code).child("participantHistory").child(uid).setValue(participantData);
                                            mDatabase.child("attendance").child(code).child(uid).setValue(participantData);
                                        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                                                .edit()
                                                .putString(PREF_ROOM_CODE, code)
                                                .apply();

                                        sessionRef = mDatabase.child("sessions").child(code);
                                        Map<String, Object> disconnectUpdates = new HashMap<>();
                                        disconnectUpdates.put("status", "left");
                                        disconnectUpdates.put("leftAt", com.google.firebase.database.ServerValue.TIMESTAMP);
                                        sessionRef.child("participants").child(uid).onDisconnect().updateChildren(disconnectUpdates);
                                        mDatabase.child("attendance").child(code).child(uid).onDisconnect().updateChildren(disconnectUpdates);
                                        isMutedListener = new ValueEventListener() {
                                            @Override
                                            public void onDataChange(@NonNull DataSnapshot s) {
                                                Boolean muted = s.child("isMuted").getValue(Boolean.class);
                                                if (muted != null && muted) {
                                                    Toast.makeText(JoinSessionActivity.this, R.string.mute_status_updated, Toast.LENGTH_SHORT).show();
                                                } else if (muted != null) {
                                                    Toast.makeText(JoinSessionActivity.this, "Unmuted", Toast.LENGTH_SHORT).show();
                                                }
                                            }

                                            @Override
                                            public void onCancelled(@NonNull DatabaseError error) { }
                                        };
                                        sessionRef.addValueEventListener(isMutedListener);

                                        String avatarId = userSnapshot.child("avatarId").getValue(String.class);
                                        if (TextUtils.isEmpty(avatarId)) avatarId = "Avatar Alpha";

                                        final String selectedAvatar = avatarId;
                                        Toast.makeText(JoinSessionActivity.this,
                                                R.string.preparing_vr_classroom, Toast.LENGTH_SHORT).show();
                                        Intent launchIntent = new Intent(JoinSessionActivity.this, StudentSessionActivity.class);
                                        launchIntent.putExtra("roomCode", code);
                                        launchIntent.putExtra("teacherName", "");
                                        startActivity(launchIntent);
                                        finish();
                                    } else {
                                        Toast.makeText(JoinSessionActivity.this, R.string.error_join_failed, Toast.LENGTH_LONG).show();
                                    }
                                });
                                });
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        Toast.makeText(JoinSessionActivity.this, R.string.error_db, Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private boolean isSessionActive(String status) {
        return TextUtils.isEmpty(status) || "active".equals(status) || "waiting".equals(status);
    }

    private long countActiveParticipants(DataSnapshot participants) {
        long count = 0;
        for (DataSnapshot participant : participants.getChildren()) {
            if (!participant.child("leftAt").exists()) count++;
        }
        return count;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        detachRejoinListener();
        if (sessionRef != null && isMutedListener != null) {
            sessionRef.removeEventListener(isMutedListener);
        }
    }
}
