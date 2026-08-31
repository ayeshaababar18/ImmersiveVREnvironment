package com.vrclassroom.app;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.EditText;
import android.widget.Toast;

import androidx.annotation.NonNull;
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
    private static final String PREFS_NAME = "vr_classroom_session";
    private static final String PREF_ROOM_CODE = "last_room_code";

    private EditText etRoomCode;
    private MaterialButton btnJoin;

    private FirebaseAuth mAuth;
    private DatabaseReference mDatabase;
    private DatabaseReference sessionRef;
    private ValueEventListener isMutedListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_join_session);

        etRoomCode = findViewById(R.id.etRoomCode);
        btnJoin = findViewById(R.id.btnJoin);

        mAuth = FirebaseAuth.getInstance();
        mDatabase = FirebaseDatabase.getInstance().getReference();

        btnJoin.setOnClickListener(v -> attemptJoin());
    }

    private void attemptJoin() {
        String code = etRoomCode.getText().toString().trim();

        if (TextUtils.isEmpty(code) || code.length() != 6) {
            etRoomCode.setError(getString(R.string.error_invalid_room_code));
            return;
        }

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

                FirebaseUser currentUserForKick = mAuth.getCurrentUser();
                if (currentUserForKick != null) {
                    DataSnapshot participant = snapshot.child("participants").child(currentUserForKick.getUid());
                    Boolean kicked = participant.child("kicked").getValue(Boolean.class);
                    Long kickedAt = participant.child("kickedAt").getValue(Long.class);
                    if (Boolean.TRUE.equals(kicked) && (kickedAt == null || System.currentTimeMillis() - kickedAt < 300000L)) {
                        Toast.makeText(JoinSessionActivity.this, "You were temporarily removed from this class.", Toast.LENGTH_LONG).show();
                        return;
                    }
                }

                String status = snapshot.child("status").getValue(String.class);
                if (!isSessionActive(status)) {
                    Toast.makeText(JoinSessionActivity.this, R.string.error_room_expired, Toast.LENGTH_SHORT).show();
                    return;
                }

                long participantCount = countActiveParticipants(snapshot.child("participants"));
                Integer maxParticipants = snapshot.child("maxParticipants").getValue(Integer.class);
                int max = maxParticipants != null ? maxParticipants : DEFAULT_MAX_PARTICIPANTS;
                boolean alreadyJoined = snapshot.child("participants").child(currentUser.getUid()).exists();
                if (!alreadyJoined && participantCount >= max) {
                    Toast.makeText(JoinSessionActivity.this, R.string.error_room_full, Toast.LENGTH_SHORT).show();
                    return;
                }

                final String uid = currentUser.getUid();
                final Boolean sessionMuted = snapshot.child("isMuted").getValue(Boolean.class);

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

                        Map<String, Object> participantData = new HashMap<>();
                        participantData.put("displayName", name);
                        participantData.put("avatarId", userSnapshot.child("avatarId").getValue(String.class));
                        participantData.put("isMuted", sessionMuted != null && sessionMuted);
                        participantData.put("studentMuted", false);
                        participantData.put("mutedByTeacher", sessionMuted != null && sessionMuted);
                        participantData.put("raisedHand", false);
                        participantData.put("lastSeenAt", System.currentTimeMillis());
                        participantData.put("joinedAt", System.currentTimeMillis());

                        // Keep permanent attendance even when the active participant
                        // later leaves. Both records must succeed or fail together.
                        Map<String, Object> attendanceUpdates = new HashMap<>();
                        attendanceUpdates.put("sessions/" + code + "/participants/" + uid,
                                participantData);
                        attendanceUpdates.put("sessions/" + code + "/participantHistory/" + uid,
                                new HashMap<>(participantData));
                        attendanceUpdates.put("attendance/" + code + "/" + uid,
                                new HashMap<>(participantData));

                        mDatabase.child("sessions").child(code).child("participants").child(uid).setValue(participantData)
                                .addOnCompleteListener(task -> {
                                    if (task.isSuccessful()) {
                                            // Admission succeeded; persist history/attendance without blocking entry.
                                            mDatabase.updateChildren(attendanceUpdates);
                                        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                                                .edit()
                                                .putString(PREF_ROOM_CODE, code)
                                                .apply();

                                        sessionRef = mDatabase.child("sessions").child(code);
                                        sessionRef.child("participants").child(uid).onDisconnect().removeValue();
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
                                        UnityTokenProvider.requestToken(new UnityTokenProvider.Callback() {
                                            @Override
                                            public void onSuccess(@NonNull String customToken) {
                                                Intent launchIntent = UnityBridge.createLaunchIntent(
                                                        JoinSessionActivity.this, code, uid, false,
                                                        "", selectedAvatar, customToken);
                                                if (launchIntent != null) {
                                                    startActivity(launchIntent);
                                                    finish();
                                                } else {
                                                    Toast.makeText(JoinSessionActivity.this,
                                                            R.string.error_unity_app_not_installed,
                                                            Toast.LENGTH_LONG).show();
                                                }
                                            }

                                            @Override
                                            public void onFailure(@NonNull Exception error) {
                                                Toast.makeText(JoinSessionActivity.this,
                                                        R.string.unity_token_failed,
                                                        Toast.LENGTH_LONG).show();
                                            }
                                        });
                                    } else {
                                        Toast.makeText(JoinSessionActivity.this, R.string.error_join_failed, Toast.LENGTH_LONG).show();
                                    }
                                });
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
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
        if (sessionRef != null && isMutedListener != null) {
            sessionRef.removeEventListener(isMutedListener);
        }
    }
}
