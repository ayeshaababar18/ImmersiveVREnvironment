package com.vrclassroom.app;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.bumptech.glide.Glide;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.HashMap;
import java.util.Map;

public class TeacherSessionActivity extends AppCompatActivity {

    private static final int MAX_PARTICIPANTS = 30;
    private static final String PREFS_NAME = "vr_classroom_teacher_session";
    private static final String PREF_ROOM_CODE = "last_room_code";

    private FirebaseAuth mAuth;
    private DatabaseReference mDatabase;

    private String roomCode;
    private String classId; // Can be null for quick sessions

    private TextView tvRoomCode;
    private TextView tvTeacherSessionDetails;
    private MaterialButton btnShareCode;
    private SwitchMaterial switchMuteAll;
    private MaterialButton btnUploadPdf;
    private android.widget.LinearLayout llSlideControls;
    private MaterialButton btnPrevSlide;
    private MaterialButton btnNextSlide;
    private TextView tvSlideCounter;

    private android.widget.ImageView ivSlidePreview;
    private MaterialButton btnOpenWhiteboard;
    private MaterialButton btnEndSession;
    private MaterialButton btnViewAttendance;
    private TextView tvParticipantsLabel;
    private android.widget.ImageButton btnRefreshParticipants;
    private android.widget.LinearLayout llParticipants;
    private MaterialButton btnTeacherMuteSelf;
    private boolean isTeacherMuted = false;

    private DatabaseReference sessionRef;
    private ValueEventListener sessionListener;
    private DatabaseReference participantsRef;
    private ValueEventListener participantsListener;

    private java.util.List<String> slideUrls = new java.util.ArrayList<>();
    private int currentSlideIndex = 0;

    private androidx.activity.result.ActivityResultLauncher<Intent> pdfPickerLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_teacher_session);

        mAuth = FirebaseAuth.getInstance();
        mDatabase = FirebaseDatabase.getInstance().getReference();

        // Get extras
        roomCode = getIntent().getStringExtra("roomCode");
        classId = getIntent().getStringExtra("classId");

        if (roomCode == null) {
            Toast.makeText(this, "Session code missing", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        // Bind views
        tvRoomCode = findViewById(R.id.tvRoomCode);
        tvTeacherSessionDetails = findViewById(R.id.tvTeacherSessionDetails);
        btnShareCode = findViewById(R.id.btnShareCode);
        switchMuteAll = findViewById(R.id.switchMuteAll);
        
        btnUploadPdf = findViewById(R.id.btnUploadPdf);
        llSlideControls = findViewById(R.id.llSlideControls);
        btnPrevSlide = findViewById(R.id.btnPrevSlide);
        btnNextSlide = findViewById(R.id.btnNextSlide);
        tvSlideCounter = findViewById(R.id.tvSlideCounter);
        
        ivSlidePreview = findViewById(R.id.ivSlidePreview);
        btnOpenWhiteboard = findViewById(R.id.btnOpenWhiteboard);
        btnEndSession = findViewById(R.id.btnEndSession);
        btnViewAttendance = findViewById(R.id.btnViewAttendance);
        tvParticipantsLabel = findViewById(R.id.tvParticipantsLabel);
        btnRefreshParticipants = findViewById(R.id.btnRefreshParticipants);
        llParticipants = findViewById(R.id.llParticipants);
        btnTeacherMuteSelf = findViewById(R.id.btnTeacherMuteSelf);

        tvRoomCode.setText(roomCode);

        // Listeners
        android.widget.ImageButton btnBackSession = findViewById(R.id.btnBackSession);
        if (btnBackSession != null) btnBackSession.setOnClickListener(v -> finish());
        
        btnShareCode.setOnClickListener(v -> shareRoomCode());
        
        btnUploadPdf.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
            intent.setType("application/pdf");
            pdfPickerLauncher.launch(intent);
        });
        
        btnPrevSlide.setOnClickListener(v -> {
            if (currentSlideIndex > 0) {
                currentSlideIndex--;
                updateProjectorSlide();
            }
        });
        
        btnNextSlide.setOnClickListener(v -> {
            if (currentSlideIndex < slideUrls.size() - 1) {
                currentSlideIndex++;
                updateProjectorSlide();
            }
        });
        
        btnOpenWhiteboard.setOnClickListener(v -> {
            Intent intent = new Intent(this, MobileWhiteboardActivity.class);
            intent.putExtra("roomCode", roomCode);
            startActivity(intent);
        });
        btnEndSession.setOnClickListener(v -> confirmEndCurrentSession());
        btnViewAttendance.setOnClickListener(v -> openAttendanceReport());
        btnRefreshParticipants.setOnClickListener(v -> {
            Toast.makeText(this, "Refreshing participants...", Toast.LENGTH_SHORT).show();
            attachParticipantsListener();
        });

        // Teacher self-mute toggle
        btnTeacherMuteSelf.setOnClickListener(v -> {
            isTeacherMuted = !isTeacherMuted;
            if (isTeacherMuted) {
                btnTeacherMuteSelf.setText("🔇 Mic Off");
                btnTeacherMuteSelf.setStrokeColor(android.content.res.ColorStateList.valueOf(
                        getResources().getColor(R.color.error)));
                // Write muted state to Firebase so Unity can react
                mDatabase.child("sessions").child(roomCode)
                        .child("teacherMuted").setValue(true);
            } else {
                btnTeacherMuteSelf.setText("🎙 Mic On");
                btnTeacherMuteSelf.setStrokeColor(android.content.res.ColorStateList.valueOf(
                        getResources().getColor(R.color.outline)));
                mDatabase.child("sessions").child(roomCode)
                        .child("teacherMuted").setValue(false);
            }
        });

        switchMuteAll.setOnCheckedChangeListener((buttonView, isChecked) -> {
            Map<String, Object> updates = new HashMap<>();
            updates.put("isMuted", isChecked);
            FirebaseUser user = mAuth.getCurrentUser();
            if (isChecked) {
                updates.put("mutedBy", user != null ? user.getUid() : "");
                updates.put("mutedAt", System.currentTimeMillis());
            } else {
                updates.put("mutedBy", null);
                updates.put("mutedAt", null);
            }

            mDatabase.child("sessions").child(roomCode)
                    .updateChildren(updates)
                    .addOnSuccessListener(unused -> updateParticipantMuteState(isChecked))
                    .addOnFailureListener(e -> Toast.makeText(this, R.string.mute_status_failed, Toast.LENGTH_SHORT).show());
        });

        pdfPickerLauncher = registerForActivityResult(
                new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                        android.net.Uri pdfUri = result.getData().getData();
                        if (pdfUri != null) {
                            processAndUploadPdf(pdfUri);
                        }
                    }
                });

        // Watch session status
        attachSessionListener();
        attachParticipantsListener();
    }

    private void processAndUploadPdf(android.net.Uri pdfUri) {
        Toast.makeText(this, "Processing PDF... Please wait", Toast.LENGTH_LONG).show();
        btnUploadPdf.setEnabled(false);

        // Check auth before proceeding
        if (mAuth.getCurrentUser() == null) {
            Toast.makeText(this, "You must be signed in to upload slides.", Toast.LENGTH_LONG).show();
            btnUploadPdf.setEnabled(true);
            return;
        }

        new Thread(() -> {
            try {
                android.os.ParcelFileDescriptor fd = getContentResolver().openFileDescriptor(pdfUri, "r");
                if (fd == null) {
                    runOnUiThread(() -> { btnUploadPdf.setEnabled(true); Toast.makeText(this, "Cannot open file.", Toast.LENGTH_SHORT).show(); });
                    return;
                }
                
                android.graphics.pdf.PdfRenderer renderer = new android.graphics.pdf.PdfRenderer(fd);
                int pageCount = renderer.getPageCount();
                
                // Explicitly provide bucket URL to avoid missing storageBucket config issues
                com.google.firebase.storage.FirebaseStorage storage = com.google.firebase.storage.FirebaseStorage.getInstance("gs://immersivevrclassroom.firebasestorage.app");
                com.google.firebase.storage.StorageReference sessionStorageRef = storage.getReference()
                        .child("sessions").child(roomCode).child("presentation");

                java.util.List<String> uploadedUrls = new java.util.ArrayList<>();
                
                // Using CountDownLatch to wait for all uploads
                java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(pageCount);
                boolean[] uploadFailed = new boolean[1];
                final String[] errorMessage = new String[1];

                for (int i = 0; i < pageCount; i++) {
                    android.graphics.pdf.PdfRenderer.Page page = renderer.openPage(i);
                    // Render to a bitmap — 1280px wide to avoid OOM on device
                    int width = 1280;
                    int height = (int) (width * ((float) page.getHeight() / page.getWidth()));
                    android.graphics.Bitmap bitmap = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.RGB_565);
                    
                    // PDF pages are often transparent, draw a white background first
                    android.graphics.Canvas canvas = new android.graphics.Canvas(bitmap);
                    canvas.drawColor(android.graphics.Color.WHITE);
                    canvas.drawBitmap(bitmap, 0, 0, null);
                    
                    page.render(bitmap, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    page.close();

                    // Compress to JPEG
                    java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
                    bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, baos);
                    byte[] data = baos.toByteArray();
                    bitmap.recycle();

                    // Upload
                    final int pageIndex = i;

                    com.google.firebase.storage.StorageReference slideRef = sessionStorageRef.child("slide_" + pageIndex + ".jpg");
                    slideRef.putBytes(data).addOnSuccessListener(taskSnapshot -> {
                        // Fetch URL with retry logic for eventual consistency
                        fetchDownloadUrlWithRetry(taskSnapshot.getStorage(), 3, pageIndex, uploadedUrls, latch, uploadFailed, errorMessage);
                    }).addOnFailureListener(e -> {
                        uploadFailed[0] = true;
                        errorMessage[0] = "Upload failed: " + e.getMessage();
                        latch.countDown();
                    });
                }
                
                latch.await();
                renderer.close();
                fd.close();
                
                runOnUiThread(() -> {
                    btnUploadPdf.setEnabled(true);
                    if (uploadFailed[0]) {
                        String msg = errorMessage[0] != null ? errorMessage[0] : "Unknown error";
                        Toast.makeText(this, "Failed to upload some slides: " + msg, Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(this, "Presentation uploaded successfully!", Toast.LENGTH_SHORT).show();
                        slideUrls = uploadedUrls;
                        currentSlideIndex = 0;
                        mDatabase.child("sessions").child(roomCode).child("slideUrls").setValue(slideUrls);
                        updateProjectorSlide();
                        updateSlideControlsUI();
                    }
                });
                
            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() -> {
                    btnUploadPdf.setEnabled(true);
                    Toast.makeText(this, "Error processing PDF: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }
    
    private void fetchDownloadUrlWithRetry(com.google.firebase.storage.StorageReference ref, int retriesLeft, int pageIndex, 
                                           java.util.List<String> uploadedUrls, java.util.concurrent.CountDownLatch latch, 
                                           boolean[] uploadFailed, String[] errorMessage) {
        ref.getDownloadUrl().addOnSuccessListener(downloadUri -> {
            synchronized (uploadedUrls) {
                while (uploadedUrls.size() <= pageIndex) {
                    uploadedUrls.add(null);
                }
                uploadedUrls.set(pageIndex, downloadUri.toString());
            }
            latch.countDown();
        }).addOnFailureListener(e -> {
            if (retriesLeft > 0) {
                // Retry after 500ms
                new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
                    fetchDownloadUrlWithRetry(ref, retriesLeft - 1, pageIndex, uploadedUrls, latch, uploadFailed, errorMessage);
                }, 500);
            } else {
                uploadFailed[0] = true;
                errorMessage[0] = "Failed to get URL after retries: " + e.getMessage();
                latch.countDown();
            }
        });
    }
    
    private void updateProjectorSlide() {
        if (slideUrls != null && !slideUrls.isEmpty() && currentSlideIndex < slideUrls.size()) {
            String url = slideUrls.get(currentSlideIndex);
            mDatabase.child("sessions").child(roomCode).child("currentSlideUrl").setValue(url)
                    .addOnSuccessListener(unused -> Toast.makeText(this, "Slide updated on Projector!", Toast.LENGTH_SHORT).show());
            updateSlideControlsUI();
        }
    }
    
    private void updateSlideControlsUI() {
        if (slideUrls == null || slideUrls.isEmpty()) {
            llSlideControls.setVisibility(View.GONE);
        } else {
            llSlideControls.setVisibility(View.VISIBLE);
            tvSlideCounter.setText(String.format(Locale.getDefault(), "Slide %d / %d", currentSlideIndex + 1, slideUrls.size()));
            btnPrevSlide.setEnabled(currentSlideIndex > 0);
            btnNextSlide.setEnabled(currentSlideIndex < slideUrls.size() - 1);
        }
    }

    private void attachSessionListener() {
        sessionRef = mDatabase.child("sessions").child(roomCode);
        sessionListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists()) {
                    // Session deleted or does not exist
                    Toast.makeText(TeacherSessionActivity.this, "Session no longer exists", Toast.LENGTH_SHORT).show();
                    cleanLocalPreferences();
                    finish();
                    return;
                }
                String status = snapshot.child("status").getValue(String.class);
                if ("closed".equals(status)) {
                    Toast.makeText(TeacherSessionActivity.this, "Session has been closed", Toast.LENGTH_SHORT).show();
                    cleanLocalPreferences();
                    finish();
                    return;
                }
                Boolean isMuted = snapshot.child("isMuted").getValue(Boolean.class);
                if (isMuted != null && isMuted != switchMuteAll.isChecked()) {
                    // Update check state without triggering listener again
                    switchMuteAll.setChecked(isMuted);
                }
                
                // Read saved slides if returning to session
                if (slideUrls == null || slideUrls.isEmpty()) {
                    DataSnapshot urlsSnap = snapshot.child("slideUrls");
                    if (urlsSnap.exists()) {
                        java.util.List<String> urls = new java.util.ArrayList<>();
                        for (DataSnapshot child : urlsSnap.getChildren()) {
                            urls.add(child.getValue(String.class));
                        }
                        slideUrls = urls;
                        updateSlideControlsUI();
                    }
                }

                String currentSlideUrl = snapshot.child("currentSlideUrl").getValue(String.class);
                if (currentSlideUrl != null && !currentSlideUrl.isEmpty()) {
                    ivSlidePreview.setVisibility(View.VISIBLE);
                    if (!isDestroyed()) {
                        Glide.with(TeacherSessionActivity.this)
                                .load(currentSlideUrl)
                                .placeholder(R.drawable.bg_image_placeholder)
                                .into(ivSlidePreview);
                    }
                } else {
                    ivSlidePreview.setVisibility(View.GONE);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
            }
        };
        sessionRef.addValueEventListener(sessionListener);
    }

    private void attachParticipantsListener() {
        if (participantsRef != null && participantsListener != null) {
            participantsRef.removeEventListener(participantsListener);
        }
        participantsRef = mDatabase.child("sessions").child(roomCode).child("participants");
        participantsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                llParticipants.removeAllViews();
                if (!snapshot.hasChildren()) {
                    TextView empty = new TextView(TeacherSessionActivity.this);
                    empty.setText(R.string.participant_roster_empty);
                    empty.setTextSize(15f);
                    empty.setPadding(8, 12, 8, 12);
                    empty.setTextColor(getResources().getColor(R.color.text_hint));
                    llParticipants.addView(empty);
                    updateTeacherSessionDetails("active", 0);
                    return;
                }

                long count = 0;
                for (DataSnapshot child : snapshot.getChildren()) {
                    // Skip participants who have left
                    Long leftAt = child.child("leftAt").getValue(Long.class);
                    if (leftAt != null) continue;
                    
                    count++;
                    String name = child.child("displayName").getValue(String.class);
                    Boolean isMuted = child.child("isMuted").getValue(Boolean.class);
                    Boolean raised = child.child("raisedHand").getValue(Boolean.class);
                    String participantId = child.getKey();

                    View participantView = getLayoutInflater().inflate(R.layout.item_participant, llParticipants, false);
                    TextView tvName = participantView.findViewById(R.id.tvParticipantName);
                    TextView tvMuted = participantView.findViewById(R.id.tvParticipantMuted);
                    TextView tvStatus = participantView.findViewById(R.id.tvParticipantStatus);
                    MaterialButton btnMuteParticipant = participantView.findViewById(R.id.btnMuteParticipant);
                    MaterialButton btnKickParticipant = participantView.findViewById(R.id.btnKickParticipant);

                    tvName.setText(name != null ? name : "(unknown)");

                    if (isMuted != null && isMuted) {
                        tvMuted.setVisibility(View.VISIBLE);
                        tvMuted.setText(R.string.participant_muted);
                        btnMuteParticipant.setText(R.string.btn_unmute_student);
                    } else {
                        tvMuted.setVisibility(View.VISIBLE);
                        tvMuted.setText(R.string.participant_unmuted);
                        btnMuteParticipant.setText(R.string.btn_mute_student);
                    }

                    if (raised != null && raised) {
                        tvStatus.setVisibility(View.VISIBLE);
                        tvName.setTextColor(getResources().getColor(android.R.color.holo_red_dark));
                    } else {
                        tvStatus.setVisibility(View.GONE);
                        tvName.setTextColor(getResources().getColor(R.color.on_surface));
                    }

                    btnMuteParticipant.setOnClickListener(v -> setParticipantMuted(participantId, !(isMuted != null && isMuted)));

                    // Kick button
                    final String displayName = name != null ? name : "this student";
                    btnKickParticipant.setOnClickListener(v -> {
                        new AlertDialog.Builder(TeacherSessionActivity.this)
                                .setTitle("Kick Student")
                                .setMessage("Remove " + displayName + " from the class?")
                                .setPositiveButton("Kick", (dialog, which) -> kickParticipant(participantId, displayName))
                                .setNegativeButton("Cancel", null)
                                .show();
                    });

                    llParticipants.addView(participantView);
                }
                updateTeacherSessionDetails("active", count);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
            }
        };
        participantsRef.addValueEventListener(participantsListener);
    }

    private void updateParticipantMuteState(boolean isMuted) {
        mDatabase.child("sessions").child(roomCode).child("participants")
                .get()
                .addOnSuccessListener(snapshot -> {
                    Map<String, Object> updates = new HashMap<>();
                    for (DataSnapshot child : snapshot.getChildren()) {
                        if (child.child("leftAt").exists()) continue;
                        updates.put(child.getKey() + "/isMuted", isMuted);
                        updates.put(child.getKey() + "/mutedByTeacher", isMuted);
                        updates.put(child.getKey() + "/muteNoticeAt", System.currentTimeMillis());
                        updates.put(child.getKey() + "/muteNotice", isMuted ? "muted" : "unmuted");
                    }
                    if (!updates.isEmpty()) {
                        mDatabase.child("sessions").child(roomCode).child("participants").updateChildren(updates);
                    }
                    Toast.makeText(this, R.string.mute_status_updated, Toast.LENGTH_SHORT).show();
                })
                .addOnFailureListener(e -> Toast.makeText(this, R.string.mute_status_failed, Toast.LENGTH_SHORT).show());
    }

    private void setParticipantMuted(String participantId, boolean muted) {
        if (participantId == null) return;
        Map<String, Object> updates = new HashMap<>();
        updates.put("isMuted", muted);
        updates.put("mutedByTeacher", muted);
        updates.put("studentMuted", false);
        updates.put("muteNotice", muted ? "muted" : "unmuted");
        updates.put("muteNoticeAt", System.currentTimeMillis());
        mDatabase.child("sessions").child(roomCode).child("participants").child(participantId)
                .updateChildren(updates)
                .addOnSuccessListener(unused -> Toast.makeText(this, R.string.participant_mute_updated, Toast.LENGTH_SHORT).show())
                .addOnFailureListener(e -> Toast.makeText(this, R.string.mute_status_failed, Toast.LENGTH_SHORT).show());
    }

    private void kickParticipant(String participantId, String displayName) {
        if (participantId == null) return;
        Map<String, Object> updates = new HashMap<>();
        updates.put("kicked", true);
        updates.put("kickedAt", System.currentTimeMillis());
        updates.put("leftAt", System.currentTimeMillis());
        mDatabase.child("sessions").child(roomCode).child("participants").child(participantId)
                .updateChildren(updates)
                .addOnSuccessListener(unused -> {
                    Toast.makeText(this, displayName + " has been removed from the class.", Toast.LENGTH_SHORT).show();
                })
                .addOnFailureListener(e -> Toast.makeText(this, "Failed to kick student: " + e.getMessage(), Toast.LENGTH_SHORT).show());
    }

    private void openAttendanceReport() {
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());
        Intent intent = new Intent(this, AttendanceReportActivity.class);
        intent.putExtra("roomCode", roomCode);
        intent.putExtra("sessionDate", today);
        startActivity(intent);
    }

    private void shareRoomCode() {
        String shareBody = getString(R.string.share_code_text, roomCode);
        Intent sharingIntent = new Intent(Intent.ACTION_SEND);
        sharingIntent.setType("text/plain");
        sharingIntent.putExtra(Intent.EXTRA_TEXT, shareBody);
        startActivity(Intent.createChooser(sharingIntent, "Share Room Code"));
    }

    private void launchUnityApp() {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        String userId = currentUser != null ? currentUser.getUid() : "";
        Intent launchIntent = UnityBridge.createLaunchIntent(this, roomCode, userId, true);

        if (launchIntent != null) {
            startActivity(launchIntent);
        } else {
            Toast.makeText(this, R.string.error_unity_app_not_installed, Toast.LENGTH_LONG).show();
        }
    }

    private void confirmEndCurrentSession() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.end_session_confirm_title)
                .setMessage(R.string.end_session_confirm_message)
                .setPositiveButton(R.string.btn_confirm, (dialog, which) -> endCurrentSession())
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void endCurrentSession() {
        Map<String, Object> updates = new HashMap<>();
        updates.put("sessions/" + roomCode + "/status", "closed");
        updates.put("sessions/" + roomCode + "/closedAt", System.currentTimeMillis());
        updates.put("sessions/" + roomCode + "/updatedAt", System.currentTimeMillis());

        if (classId != null) {
            updates.put("classes/" + classId + "/activeSessionCode", null);
            updates.put("classes/" + classId + "/status", "idle");
        }

        mDatabase.updateChildren(updates)
                .addOnSuccessListener(unused -> {
                    Toast.makeText(this, R.string.session_ended, Toast.LENGTH_SHORT).show();
                    cleanLocalPreferences();
                    finish();
                })
                .addOnFailureListener(e -> {
                    Toast.makeText(this, "Failed to end session: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
    }

    private void cleanLocalPreferences() {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                .remove(PREF_ROOM_CODE)
                .remove("last_class_id")
                .apply();
    }

    private void updateTeacherSessionDetails(String status, long participantCount) {
        if (tvTeacherSessionDetails == null) return;
        tvTeacherSessionDetails.setText(getString(
                R.string.session_details_teacher,
                roomCode,
                status,
                participantCount,
                MAX_PARTICIPANTS));
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (sessionRef != null && sessionListener != null) {
            sessionRef.removeEventListener(sessionListener);
        }
        if (participantsRef != null && participantsListener != null) {
            participantsRef.removeEventListener(participantsListener);
        }
    }
}
