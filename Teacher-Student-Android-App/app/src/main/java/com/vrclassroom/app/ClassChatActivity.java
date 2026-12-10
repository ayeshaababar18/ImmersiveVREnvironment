package com.vrclassroom.app;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.ChildEventListener;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.Query;
import com.google.firebase.database.ServerValue;
import com.google.firebase.database.ValueEventListener;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Real-time class chat between teacher and enrolled students for a specific class.
 * Messages are stored under Firebase RTDB at classChats/{classId}/{messageId}.
 */
public class ClassChatActivity extends AppCompatActivity {

    public static final String EXTRA_CLASS_ID = "classId";
    public static final String EXTRA_CLASS_NAME = "className";

    private String classId;
    private String currentUid;
    private String currentUserName = "User";
    private String currentUserRole = "student";
    private boolean accessVerified = false;

    private DatabaseReference mDatabase;
    private Query chatQuery;
    private ChildEventListener chatListener;

    private RecyclerView rvMessages;
    private TextView tvEmpty;
    private ProgressBar pbLoading;
    private EditText etMessage;
    private MaterialButton btnSend;
    private TextView tvClassName;

    private final List<ChatMessage> messages = new ArrayList<>();
    private final Set<String> messageIds = new HashSet<>();
    private ChatAdapter adapter;

    private static class ChatMessage {
        String id;
        String senderId;
        String senderName;
        String senderRole;
        String text;
        long timestamp;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_class_chat);

        classId = getIntent().getStringExtra(EXTRA_CLASS_ID);
        String className = getIntent().getStringExtra(EXTRA_CLASS_NAME);

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || TextUtils.isEmpty(classId)) {
            Toast.makeText(this, R.string.chat_access_denied, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        currentUid = user.getUid();
        mDatabase = FirebaseDatabase.getInstance().getReference();

        tvClassName = findViewById(R.id.tvChatClassName);
        if (!TextUtils.isEmpty(className)) {
            tvClassName.setText(className);
        }
        ImageButton btnBack = findViewById(R.id.btnChatBack);
        btnBack.setOnClickListener(v -> finish());

        rvMessages = findViewById(R.id.rvChatMessages);
        tvEmpty = findViewById(R.id.tvChatEmpty);
        pbLoading = findViewById(R.id.pbChatLoading);
        etMessage = findViewById(R.id.etChatMessage);
        btnSend = findViewById(R.id.btnSendMessage);

        LinearLayoutManager lm = new LinearLayoutManager(this);
        lm.setStackFromEnd(true);
        rvMessages.setLayoutManager(lm);
        adapter = new ChatAdapter();
        rvMessages.setAdapter(adapter);

        btnSend.setEnabled(false);
        btnSend.setOnClickListener(v -> sendMessage());

        loadUserProfileAndVerifyMembership(user);
    }

    private void loadUserProfileAndVerifyMembership(FirebaseUser user) {
        mDatabase.child("users").child(currentUid).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                String fullName = snapshot.child("fullName").getValue(String.class);
                String displayName = snapshot.child("displayName").getValue(String.class);
                String role = snapshot.child("role").getValue(String.class);
                if (!TextUtils.isEmpty(fullName)) {
                    currentUserName = fullName;
                } else if (!TextUtils.isEmpty(displayName)) {
                    currentUserName = displayName;
                } else if (!TextUtils.isEmpty(user.getDisplayName())) {
                    currentUserName = user.getDisplayName();
                } else if (!TextUtils.isEmpty(user.getEmail())) {
                    currentUserName = user.getEmail();
                }
                if (!TextUtils.isEmpty(role)) {
                    currentUserRole = role;
                }
                verifyClassMembership();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                verifyClassMembership();
            }
        });
    }

    private void verifyClassMembership() {
        mDatabase.child("classes").child(classId).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot classSnap) {
                if (!classSnap.exists()) {
                    denyAccess();
                    return;
                }
                String name = classSnap.child("name").getValue(String.class);
                if (!TextUtils.isEmpty(name)) {
                    tvClassName.setText(name);
                }
                String teacherId = classSnap.child("teacherId").getValue(String.class);
                boolean isTeacher = currentUid.equals(teacherId);
                boolean isEnrolledInClass = classSnap.child("enrolledStudents").child(currentUid).exists();
                if (isTeacher || isEnrolledInClass) {
                    grantAccess();
                    return;
                }
                mDatabase.child("enrollments").child(currentUid).child(classId)
                        .addListenerForSingleValueEvent(new ValueEventListener() {
                            @Override
                            public void onDataChange(@NonNull DataSnapshot enrollSnap) {
                                if (enrollSnap.exists()) {
                                    grantAccess();
                                } else {
                                    denyAccess();
                                }
                            }

                            @Override
                            public void onCancelled(@NonNull DatabaseError error) {
                                denyAccess();
                            }
                        });
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                denyAccess();
            }
        });
    }

    private void grantAccess() {
        accessVerified = true;
        btnSend.setEnabled(true);
        attachChatListener();
    }

    private void denyAccess() {
        Toast.makeText(this, R.string.chat_access_denied, Toast.LENGTH_LONG).show();
        finish();
    }

    private void attachChatListener() {
        chatQuery = mDatabase.child("classChats").child(classId).orderByChild("timestamp").limitToLast(200);
        chatQuery.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                pbLoading.setVisibility(View.GONE);
                tvEmpty.setVisibility(messages.isEmpty() ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                pbLoading.setVisibility(View.GONE);
                Toast.makeText(ClassChatActivity.this,
                        FirebaseErrorParser.getFriendlyErrorMessage(error.toException(), ClassChatActivity.this),
                        Toast.LENGTH_SHORT).show();
            }
        });

        chatListener = new ChildEventListener() {
            @Override
            public void onChildAdded(@NonNull DataSnapshot snapshot, String previousChildName) {
                String id = snapshot.getKey();
                if (id == null || messageIds.contains(id)) return;
                ChatMessage msg = new ChatMessage();
                msg.id = id;
                msg.senderId = snapshot.child("senderId").getValue(String.class);
                msg.senderName = snapshot.child("senderName").getValue(String.class);
                msg.senderRole = snapshot.child("senderRole").getValue(String.class);
                msg.text = snapshot.child("text").getValue(String.class);
                Long ts = snapshot.child("timestamp").getValue(Long.class);
                msg.timestamp = ts != null ? ts : System.currentTimeMillis();

                messageIds.add(id);
                messages.add(msg);
                adapter.notifyItemInserted(messages.size() - 1);
                pbLoading.setVisibility(View.GONE);
                tvEmpty.setVisibility(View.GONE);
                rvMessages.scrollToPosition(messages.size() - 1);
            }

            @Override
            public void onChildChanged(@NonNull DataSnapshot snapshot, String previousChildName) {
                String id = snapshot.getKey();
                if (id == null) return;
                Long ts = snapshot.child("timestamp").getValue(Long.class);
                if (ts == null) return;
                for (int i = 0; i < messages.size(); i++) {
                    if (id.equals(messages.get(i).id)) {
                        messages.get(i).timestamp = ts;
                        adapter.notifyItemChanged(i);
                        break;
                    }
                }
            }

            @Override
            public void onChildRemoved(@NonNull DataSnapshot snapshot) {}

            @Override
            public void onChildMoved(@NonNull DataSnapshot snapshot, String previousChildName) {}

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                pbLoading.setVisibility(View.GONE);
            }
        };
        chatQuery.addChildEventListener(chatListener);
    }

    private void sendMessage() {
        if (!accessVerified) return;
        String text = etMessage.getText() != null ? etMessage.getText().toString().trim() : "";
        if (TextUtils.isEmpty(text)) return;
        if (text.length() > 1000) {
            Toast.makeText(this, "Message is too long (max 1000 characters).", Toast.LENGTH_SHORT).show();
            return;
        }

        btnSend.setEnabled(false);
        Map<String, Object> msgData = new HashMap<>();
        msgData.put("senderId", currentUid);
        msgData.put("senderName", currentUserName);
        msgData.put("senderRole", currentUserRole);
        msgData.put("text", text);
        msgData.put("timestamp", ServerValue.TIMESTAMP);

        mDatabase.child("classChats").child(classId).push().setValue(msgData)
                .addOnSuccessListener(unused -> {
                    etMessage.setText("");
                    btnSend.setEnabled(true);
                })
                .addOnFailureListener(e -> {
                    btnSend.setEnabled(true);
                    Toast.makeText(this,
                            FirebaseErrorParser.getFriendlyErrorMessage(e, this),
                            Toast.LENGTH_SHORT).show();
                });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (chatQuery != null && chatListener != null) {
            chatQuery.removeEventListener(chatListener);
        }
    }

    private class ChatAdapter extends RecyclerView.Adapter<ChatAdapter.ViewHolder> {

        private final SimpleDateFormat timeFmt = new SimpleDateFormat("MMM d, hh:mm a", Locale.getDefault());

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_chat_message, parent, false);
            return new ViewHolder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            ChatMessage msg = messages.get(position);
            boolean isMine = currentUid != null && currentUid.equals(msg.senderId);

            holder.llRow.setGravity(isMine ? Gravity.END : Gravity.START);
            holder.card.setCardBackgroundColor(ContextCompat.getColor(
                    ClassChatActivity.this,
                    isMine ? R.color.surface_variant : R.color.surface));
            holder.card.setStrokeColor(ContextCompat.getColor(
                    ClassChatActivity.this,
                    isMine ? R.color.primary : R.color.divider));

            holder.tvSender.setText(TextUtils.isEmpty(msg.senderName) ? "User" : msg.senderName);
            if ("teacher".equalsIgnoreCase(msg.senderRole)) {
                holder.tvRole.setText("Teacher");
                holder.tvRole.setVisibility(View.VISIBLE);
            } else {
                holder.tvRole.setVisibility(View.GONE);
            }
            holder.tvText.setText(msg.text != null ? msg.text : "");
            holder.tvTime.setText(msg.timestamp > 0 ? timeFmt.format(new Date(msg.timestamp)) : "");
        }

        @Override
        public int getItemCount() {
            return messages.size();
        }

        class ViewHolder extends RecyclerView.ViewHolder {
            final LinearLayout llRow;
            final MaterialCardView card;
            final TextView tvSender, tvRole, tvText, tvTime;

            ViewHolder(@NonNull View itemView) {
                super(itemView);
                llRow = itemView.findViewById(R.id.llMessageRow);
                card = itemView.findViewById(R.id.cardMessage);
                tvSender = itemView.findViewById(R.id.tvSenderName);
                tvRole = itemView.findViewById(R.id.tvSenderRole);
                tvText = itemView.findViewById(R.id.tvMessageText);
                tvTime = itemView.findViewById(R.id.tvMessageTime);
            }
        }
    }
}
