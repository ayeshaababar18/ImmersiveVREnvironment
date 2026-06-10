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

    private EditText etRoomCode;
    private MaterialButton btnJoin;

    private FirebaseAuth mAuth;
    private DatabaseReference mDatabase;
    private DatabaseReference sessionRef;
    private com.google.firebase.database.ValueEventListener isMutedListener;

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

        // Check session existence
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

                String uid = currentUser.getUid();
                String displayName = currentUser.getDisplayName() != null ? currentUser.getDisplayName() : currentUser.getEmail();

                Map<String, Object> participantData = new HashMap<>();
                participantData.put("displayName", displayName);
                participantData.put("isMuted", false);
                participantData.put("raisedHand", false);
                participantData.put("joinedAt", System.currentTimeMillis());

                mDatabase.child("sessions").child(code).child("participants").child(uid)
                        .setValue(participantData)
                        .addOnCompleteListener(task -> {
                            if (task.isSuccessful()) {
                                // Attach a listener to observe session-level changes (e.g., isMuted)
                                sessionRef = mDatabase.child("sessions").child(code);
                                isMutedListener = new com.google.firebase.database.ValueEventListener() {
                                    @Override
                                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                                        Boolean muted = null;
                                        if (snapshot.child("isMuted").getValue() != null) {
                                            muted = snapshot.child("isMuted").getValue(Boolean.class);
                                        }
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

                                // Start lightweight foreground reconnect monitoring while activity is alive
                                ConnectionManager.getInstance().startMonitoring(() -> {
                                    // No-op callback; could trigger a lightweight read to confirm connectivity
                                });

                                // Launch Unity with ROOM_CODE and USER_ID
                                Intent launchIntent = UnityBridge.createLaunchIntent(JoinSessionActivity.this, code, uid);
                                if (launchIntent != null) {
                                    startActivity(launchIntent);
                                } else {
                                    Toast.makeText(JoinSessionActivity.this, R.string.error_unity_app_not_installed, Toast.LENGTH_LONG).show();
                                }
                                finish();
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
    protected void onDestroy() {
        super.onDestroy();
        if (sessionRef != null && isMutedListener != null) {
            sessionRef.removeEventListener(isMutedListener);
        }
        ConnectionManager.getInstance().stopMonitoring();
    }
}
