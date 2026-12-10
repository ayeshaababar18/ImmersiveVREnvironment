package com.vrclassroom.app;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.MutableData;
import com.google.firebase.database.Query;
import com.google.firebase.database.ServerValue;
import com.google.firebase.database.Transaction;
import com.google.firebase.database.ValueEventListener;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

public class TeacherDashboardActivity extends AppCompatActivity {

    private static final int MAX_PARTICIPANTS = 30;
    private static final int ROOM_CODE_RETRY_LIMIT = 8;
    
    private static final String PREFS_NAME = "vr_classroom_teacher_session";
    private static final String PREF_ROOM_CODE = "last_room_code";

    private FirebaseAuth mAuth;
    private DatabaseReference mDatabase;

    private TextView tvWelcome, tvRoomCode, tvTeacherSessionDetails;
    private MaterialButton btnGenerateCode, btnEndSession, btnLogout, btnShareCode, btnViewHistory, btnEditProfile;
    private android.widget.ImageButton btnRefreshParticipants;
    private SwitchMaterial switchMuteAll;
    private android.widget.LinearLayout llParticipants, llPreviousMeetings;
    private TextView tvParticipantsLabel, tvPreviousMeetingsTitle;

    // Tabs layout containers
    private View llClassesContainer, llHistoryContainer;
    private View navHome, navHistory, navProfile, navLogout;
    private android.widget.ImageView ivNavHome, ivNavHistory;
    private android.widget.TextView tvNavHome, tvNavHistory;

    // Class management fields
    private MaterialButton btnCreateClass;
    private LinearLayout llClassesList;
    private TextView tvNoClasses;
    private ValueEventListener classesListener;
    private Query classesRef;
    private DataSnapshot lastClassesSnapshot;
    // Classes whose roster is expanded; the realtime listener re-renders cards, so the state is kept here.
    private final Set<String> expandedRosterClassIds = new HashSet<>();
    // Classes currently being auto-ended, so one stale class is not ended twice at once.
    private final Set<String> endingClassIds = new HashSet<>();
    // Enrollments being written (classId|normalized email or student ID), so a double tap cannot start two writes.
    private final Set<String> enrollInFlight = new HashSet<>();
    private boolean sessionStartChecking = false;
    private final Handler sweepHandler = new Handler(Looper.getMainLooper());
    private final Runnable sweepRunnable = new Runnable() {
        @Override
        public void run() {
            verifyLiveSessions(lastClassesSnapshot);
            sweepHandler.postDelayed(this, SessionLiveness.SWEEP_INTERVAL_MS);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_teacher_dashboard);

        UiMotion.animateEntrance(findViewById(R.id.llClassesContainer), 60L);
        UiMotion.animateEntrance(findViewById(R.id.cardSessionCode), 140L);
        UiMotion.addPressFeedback(findViewById(android.R.id.content));

        mAuth = FirebaseAuth.getInstance();
        mDatabase = FirebaseDatabase.getInstance().getReference();

        
        
        // Bind UI elements
        tvWelcome = findViewById(R.id.tvWelcome);
        tvRoomCode = findViewById(R.id.tvRoomCode);
        tvTeacherSessionDetails = findViewById(R.id.tvTeacherSessionDetails);
        btnGenerateCode = findViewById(R.id.btnGenerateCode);
        btnEndSession = findViewById(R.id.btnEndSession);
        switchMuteAll = findViewById(R.id.switchMuteAll);
        tvParticipantsLabel = findViewById(R.id.tvParticipantsLabel);
        llParticipants = findViewById(R.id.llParticipants);
        btnLogout = findViewById(R.id.btnLogout);
        btnShareCode = findViewById(R.id.btnShareCode);
        btnViewHistory = findViewById(R.id.btnViewHistory);
        tvPreviousMeetingsTitle = findViewById(R.id.tvPreviousMeetingsTitle);
        llPreviousMeetings = findViewById(R.id.llPreviousMeetings);
        btnRefreshParticipants = findViewById(R.id.btnRefreshParticipants);
        btnEditProfile = findViewById(R.id.btnEditProfile);
        btnCreateClass = findViewById(R.id.btnCreateClass);
        llClassesList = findViewById(R.id.llClassesList);
        tvNoClasses = findViewById(R.id.tvNoClasses);

        // Bind tab views
        llClassesContainer = findViewById(R.id.llClassesContainer);
        llHistoryContainer = findViewById(R.id.llHistoryContainer);
        navHome = findViewById(R.id.navHome);
        navHistory = findViewById(R.id.navHistory);
        navProfile = findViewById(R.id.navProfile);
        navLogout = findViewById(R.id.navLogout);
        ivNavHome = findViewById(R.id.ivNavHome);
        ivNavHistory = findViewById(R.id.ivNavHistory);
        tvNavHome = findViewById(R.id.tvNavHome);
        tvNavHistory = findViewById(R.id.tvNavHistory);

        // Click listeners
        android.widget.ImageButton btnBackActiveSession = findViewById(R.id.btnBackActiveSession);
        if (btnBackActiveSession != null) btnBackActiveSession.setOnClickListener(v -> finish());
        
        navHome.setOnClickListener(v -> selectTab(true));
        navHistory.setOnClickListener(v -> selectTab(false));
        navProfile.setOnClickListener(v -> startActivity(new Intent(TeacherDashboardActivity.this, ProfileEditActivity.class)));
        navLogout.setOnClickListener(v -> confirmLogout());
        btnLogout.setOnClickListener(v -> confirmLogout());

        btnCreateClass.setOnClickListener(v -> showCreateClassDialog());
        btnGenerateCode.setOnClickListener(v -> generateRoomCode());

        // Default tab selection
        selectTab(true);

        // Display the teacher's name/email
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser != null) {
            tvWelcome.setText(getString(R.string.welcome_teacher) + "\n" + currentUser.getEmail());
        }

        restoreActiveSession();
    }

    private void selectTab(boolean isHome) {
        if (isHome) {
            llClassesContainer.setVisibility(View.VISIBLE);
            llHistoryContainer.setVisibility(View.GONE);
            ivNavHome.setColorFilter(getResources().getColor(R.color.primary));
            tvNavHome.setTextColor(getResources().getColor(R.color.primary));
            tvNavHome.setTypeface(null, android.graphics.Typeface.BOLD);

            ivNavHistory.setColorFilter(getResources().getColor(R.color.text_hint));
            tvNavHistory.setTextColor(getResources().getColor(R.color.text_hint));
            tvNavHistory.setTypeface(null, android.graphics.Typeface.NORMAL);
        } else {
            llClassesContainer.setVisibility(View.GONE);
            llHistoryContainer.setVisibility(View.VISIBLE);
            ivNavHome.setColorFilter(getResources().getColor(R.color.text_hint));
            tvNavHome.setTextColor(getResources().getColor(R.color.text_hint));
            tvNavHome.setTypeface(null, android.graphics.Typeface.NORMAL);

            ivNavHistory.setColorFilter(getResources().getColor(R.color.primary));
            tvNavHistory.setTextColor(getResources().getColor(R.color.primary));
            tvNavHistory.setTypeface(null, android.graphics.Typeface.BOLD);
            
            loadPreviousSessions();
        }
    }

    private void restoreActiveSession() {
        String roomCode = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getString(PREF_ROOM_CODE, "");
        if (TextUtils.isEmpty(roomCode)) return;

        mDatabase.child("sessions").child(roomCode)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (SessionLiveness.isLive(snapshot, System.currentTimeMillis())) {
                            String classId = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getString("last_class_id", null);
                            Intent intent = new Intent(TeacherDashboardActivity.this, TeacherSessionActivity.class);
                            intent.putExtra("roomCode", roomCode);
                            intent.putExtra("classId", classId);
                            startActivity(intent);
                        } else {
                            String staleClassId = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getString("last_class_id", null);
                            getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                                    .remove(PREF_ROOM_CODE)
                                    .remove("last_class_id")
                                    .apply();
                            // A session that is still marked active but has stopped sending heartbeats
                            // would otherwise stay "running" forever; close it now.
                            if (snapshot.exists()
                                    && SessionLiveness.isActiveStatus(snapshot.child("status").getValue(String.class))) {
                                endStaleClass(staleClassId, roomCode, true);
                            }
                        }
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                    }
                });
    }

    private void generateRoomCode() {
        if (!NetworkUtils.isOnline(this)) {
            Toast.makeText(this, R.string.error_offline, Toast.LENGTH_SHORT).show();
            return;
        }

        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null || sessionStartChecking) return;

        btnGenerateCode.setEnabled(false);
        ensureNoLiveSessionBeforeStart(currentUser, () -> findUniqueRoomCode(currentUser, null, 0));
    }

    private void startClassSession(String classId) {
        if (!NetworkUtils.isOnline(this)) {
            Toast.makeText(this, R.string.error_offline, Toast.LENGTH_SHORT).show();
            return;
        }

        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null || sessionStartChecking) return;

        ensureNoLiveSessionBeforeStart(currentUser, () -> findUniqueRoomCode(currentUser, classId, 0));
    }

    /**
     * Verifies in Firebase that this teacher does not already have an active (non-stale)
     * class or quick session running before starting a new one. Stale classes are closed first.
     */
    private void ensureNoLiveSessionBeforeStart(FirebaseUser currentUser, Runnable onAllowed) {
        sessionStartChecking = true;
        mDatabase.child("classes").orderByChild("teacherId").equalTo(currentUser.getUid()).get()
                .addOnSuccessListener(classesSnap -> {
                    List<DataSnapshot> liveCandidates = new ArrayList<>();
                    if (classesSnap != null && classesSnap.exists()) {
                        for (DataSnapshot entry : classesSnap.getChildren()) {
                            if (!TextUtils.isEmpty(entry.getKey())
                                    && isLiveClassStatus(entry.child("status").getValue(String.class))) {
                                liveCandidates.add(entry);
                            }
                        }
                    }
                    checkLiveClassCandidates(currentUser, liveCandidates, 0, onAllowed);
                })
                .addOnFailureListener(e -> {
                    sessionStartChecking = false;
                    btnGenerateCode.setEnabled(true);
                    Toast.makeText(this, "Could not verify active sessions: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
    }

    private void checkLiveClassCandidates(FirebaseUser currentUser, List<DataSnapshot> candidates, int idx, Runnable onAllowed) {
        if (idx >= candidates.size()) {
            checkStandaloneSavedSession(currentUser, onAllowed);
            return;
        }
        DataSnapshot cand = candidates.get(idx);
        String cid = cand.getKey();
        String code = cand.child("activeSessionCode").getValue(String.class);
        String cname = classDisplayName(cand);
        if (TextUtils.isEmpty(code)) {
            endStaleClass(cid, null, false);
            checkLiveClassCandidates(currentUser, candidates, idx + 1, onAllowed);
            return;
        }
        mDatabase.child("sessions").child(code).get()
                .addOnSuccessListener(sessionSnap -> {
                    if (!SessionLiveness.isLive(sessionSnap, System.currentTimeMillis())) {
                        endStaleClass(cid, code, sessionSnap != null && sessionSnap.exists());
                        checkLiveClassCandidates(currentUser, candidates, idx + 1, onAllowed);
                        return;
                    }
                    sessionStartChecking = false;
                    btnGenerateCode.setEnabled(true);
                    showAlreadyLiveSessionDialog(cid, code, cname);
                })
                .addOnFailureListener(e -> {
                    sessionStartChecking = false;
                    btnGenerateCode.setEnabled(true);
                    Toast.makeText(this, "Could not verify active sessions: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
    }

    private void checkStandaloneSavedSession(FirebaseUser currentUser, Runnable onAllowed) {
        String savedCode = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getString(PREF_ROOM_CODE, null);
        if (TextUtils.isEmpty(savedCode)) {
            sessionStartChecking = false;
            onAllowed.run();
            return;
        }
        mDatabase.child("sessions").child(savedCode).get()
                .addOnSuccessListener(sessionSnap -> {
                    sessionStartChecking = false;
                    if (SessionLiveness.isOwnedByTeacher(sessionSnap, currentUser.getUid())
                            && SessionLiveness.isLive(sessionSnap, System.currentTimeMillis())) {
                        btnGenerateCode.setEnabled(true);
                        String sessionClassId = sessionSnap.child("classId").getValue(String.class);
                        String sessionClassName = sessionSnap.child("className").getValue(String.class);
                        showAlreadyLiveSessionDialog(
                                sessionClassId,
                                savedCode,
                                !TextUtils.isEmpty(sessionClassName) ? sessionClassName : "Quick Session");
                    } else {
                        onAllowed.run();
                    }
                })
                .addOnFailureListener(e -> {
                    sessionStartChecking = false;
                    btnGenerateCode.setEnabled(true);
                    Toast.makeText(this, "Could not verify active sessions: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
    }

    private void showAlreadyLiveSessionDialog(String liveClassId, String liveRoomCode, String liveName) {
        if (isFinishing() || isDestroyed()) return;
        new AlertDialog.Builder(this)
                .setTitle(R.string.title_live_class_already_running)
                .setMessage(getString(R.string.error_live_class_already_running, liveName, liveRoomCode))
                .setPositiveButton(R.string.btn_open_active_class, (dialog, which) -> {
                    Intent intent = new Intent(TeacherDashboardActivity.this, TeacherSessionActivity.class);
                    intent.putExtra("roomCode", liveRoomCode);
                    intent.putExtra("classId", liveClassId);
                    startActivity(intent);
                })
                .setNegativeButton(android.R.string.ok, null)
                .show();
    }

    private void findUniqueRoomCode(FirebaseUser currentUser, String classId, int attempt) {
        if (classId != null) {
            mDatabase.child("classes").child(classId).child("roomCode").get().addOnSuccessListener(snap -> {
                String existingCode = snap.getValue(String.class);
                if (existingCode != null) {
                    // Check if this session already exists (edge case)
                    mDatabase.child("sessions").child(existingCode).get().addOnSuccessListener(sessionSnap -> {
                        saveRoomCode(currentUser, existingCode, classId);
                    });
                } else {
                    // FALLBACK: Generate one for old classes that don't have it yet
                    String potentialCode = String.valueOf(100000 + new Random().nextInt(900000));
                    mDatabase.child("classes").child(classId).child("roomCode").setValue(potentialCode)
                            .addOnSuccessListener(aVoid -> saveRoomCode(currentUser, potentialCode, classId));
                }
            }).addOnFailureListener(e -> {
                btnGenerateCode.setEnabled(true);
                Toast.makeText(this, "Failed to retrieve room code: " + e.getMessage(), Toast.LENGTH_LONG).show();
            });
        } else {
            // Instant room code generation without a pre-saved class
            if (attempt >= 10) {
                btnGenerateCode.setEnabled(true);
                Toast.makeText(this, "Could not generate unique room code. Try again.", Toast.LENGTH_SHORT).show();
                return;
            }
            String potentialCode = String.valueOf(100000 + new Random().nextInt(900000));
            mDatabase.child("sessions").child(potentialCode).child("status").get().addOnSuccessListener(snap -> {
                if (snap.exists() && "active".equals(snap.getValue(String.class))) {
                    findUniqueRoomCode(currentUser, null, attempt + 1);
                } else {
                    saveRoomCode(currentUser, potentialCode, null);
                }
            }).addOnFailureListener(e -> {
                btnGenerateCode.setEnabled(true);
                Toast.makeText(this, "Error generating code: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            });
        }
    }

    private void saveRoomCode(FirebaseUser currentUser, String roomCodeStr, String classId) {
        Map<String, Object> sessionData = new HashMap<>();
        sessionData.put("teacherId", currentUser.getUid());
        String teacherName = currentUser.getDisplayName();
        if (TextUtils.isEmpty(teacherName)) teacherName = currentUser.getEmail();
        sessionData.put("teacherName", TextUtils.isEmpty(teacherName) ? "Teacher" : teacherName);
        sessionData.put("status", "active");
        sessionData.put("isMuted", false);
        sessionData.put("teachingMode", "android_console");
        sessionData.put("vrParticipantsOnly", true);
        sessionData.put("maxParticipants", MAX_PARTICIPANTS);
        sessionData.put("participantCount", 0);
        sessionData.put("participants", new HashMap<>());
        long sessionStartAt = System.currentTimeMillis();
        sessionData.put("createdAt", sessionStartAt);
        sessionData.put("startedAt", sessionStartAt);
        sessionData.put("updatedAt", sessionStartAt);
        sessionData.put(SessionLiveness.FIELD_LAST_ACTIVE, ServerValue.TIMESTAMP);
        Map<String, Object> broadcastState = new HashMap<>();
        broadcastState.put("online", false);
        broadcastState.put("micMuted", false);
        broadcastState.put("screenShareStarting", false);
        broadcastState.put("screenSharing", false);
        sessionData.put("broadcast", broadcastState);
        if (classId != null) {
            sessionData.put("classId", classId);
        }

        Map<String, Object> updates = new HashMap<>();
        updates.put("sessions/" + roomCodeStr, sessionData);
        if (classId != null) {
            updates.put("classes/" + classId + "/activeSessionCode", roomCodeStr);
            updates.put("classes/" + classId + "/status", "in_session");
        }

        mDatabase.updateChildren(updates)
                .addOnCompleteListener(task -> {
                    btnGenerateCode.setEnabled(true);
                    if (task.isSuccessful()) {
                        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                                .putString(PREF_ROOM_CODE, roomCodeStr)
                                .putString("last_class_id", classId)
                                .apply();

                        Intent intent = new Intent(TeacherDashboardActivity.this, TeacherSessionActivity.class);
                        intent.putExtra("roomCode", roomCodeStr);
                        intent.putExtra("classId", classId);
                        startActivity(intent);

                        Toast.makeText(this, R.string.code_generated_success, Toast.LENGTH_SHORT).show();
                    } else {
                        String errorMsg = task.getException() != null ? task.getException().getMessage() : "Unknown error";
                        Toast.makeText(this, "Failed to start session: " + errorMsg, Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void showCreateClassDialog() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(48, 24, 48, 8);
        EditText nameInput = new EditText(this);
        nameInput.setHint(R.string.dialog_create_class_hint);
        EditText subjectInput = new EditText(this);
        subjectInput.setHint(R.string.dialog_class_subject_hint);
        form.addView(nameInput);
        form.addView(subjectInput);
        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_create_class_title)
                .setView(form)
                .setPositiveButton(R.string.btn_create_class, (dialog, which) -> {
                    String name = nameInput.getText().toString().trim();
                    String subject = subjectInput.getText().toString().trim();
                    if (TextUtils.isEmpty(name)) {
                        Toast.makeText(this, R.string.error_empty_class_name, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    createClass(name, subject);
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void createClass(String className, String subject) {
        FirebaseUser user = mAuth.getCurrentUser();
        if (user == null) return;
        generateUniqueClassRoomCode(user, className, subject, 0);
    }

    private void generateUniqueClassRoomCode(FirebaseUser user, String className, String subject, int attempt) {
        if (attempt >= 10) {
            Toast.makeText(this, "Could not generate unique class code", Toast.LENGTH_SHORT).show();
            return;
        }
        String potentialCode = String.valueOf(100000 + new Random().nextInt(900000));
        mDatabase.child("classes").orderByChild("roomCode").equalTo(potentialCode).get().addOnSuccessListener(snap -> {
            if (snap.exists()) {
                generateUniqueClassRoomCode(user, className, subject, attempt + 1);
            } else {
                saveNewClass(user, className, subject, potentialCode);
            }
        }).addOnFailureListener(e -> {
            Toast.makeText(this, "Error generating code: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        });
    }

    private void saveNewClass(FirebaseUser user, String className, String subject, String generatedRoomCode) {
        String classId = mDatabase.child("classes").push().getKey();
        if (classId == null) return;

        Map<String, Object> classData = new HashMap<>();
        classData.put("name", className);
        classData.put("subject", TextUtils.isEmpty(subject) ? "General class" : subject);
        classData.put("teacherId", user.getUid());
        classData.put("teacherName", TextUtils.isEmpty(user.getDisplayName())
                ? user.getEmail() : user.getDisplayName());
        classData.put("createdAt", System.currentTimeMillis());
        classData.put("activeSessionCode", null);
        classData.put("status", "idle");
        classData.put("roomCode", generatedRoomCode);

        Map<String, Object> updates = new HashMap<>();
        updates.put("classes/" + classId, classData);
        updates.put("users/" + user.getUid() + "/classes/" + classId, true);

        mDatabase.updateChildren(updates)
                .addOnSuccessListener(unused -> Toast.makeText(this, R.string.class_created_success, Toast.LENGTH_SHORT).show())
                .addOnFailureListener(e -> Toast.makeText(this, "Failed: " + e.getMessage(), Toast.LENGTH_SHORT).show());
    }

    private boolean isLiveClassStatus(String status) {
        return SessionLiveness.isLiveClassStatus(status);
    }

    private void loadTeacherClasses() {
        FirebaseUser user = mAuth.getCurrentUser();
        if (user == null) return;

        // Keep exactly one live listener so old callbacks cannot append a second copy of a card.
        // The query is the same one the web dashboard uses (classes owned by this teacher), so a
        // class created on any client shows up here without needing the users/{uid}/classes index.
        if (classesRef != null && classesListener != null) return;
        classesRef = mDatabase.child("classes").orderByChild("teacherId").equalTo(user.getUid());
        classesListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                lastClassesSnapshot = snapshot;
                llClassesList.removeAllViews();
                if (!snapshot.exists() || !snapshot.hasChildren()) {
                    tvNoClasses.setVisibility(View.VISIBLE);
                    updateLiveHeader(0);
                    return;
                }
                tvNoClasses.setVisibility(View.GONE);

                // Live classes first, then by name.
                List<DataSnapshot> classes = new ArrayList<>();
                for (DataSnapshot entry : snapshot.getChildren()) {
                    if (!TextUtils.isEmpty(entry.getKey())) classes.add(entry);
                }
                Collections.sort(classes, (a, b) -> {
                    boolean liveA = isLiveClassStatus(a.child("status").getValue(String.class));
                    boolean liveB = isLiveClassStatus(b.child("status").getValue(String.class));
                    if (liveA != liveB) return liveA ? -1 : 1;
                    return classDisplayName(a).compareToIgnoreCase(classDisplayName(b));
                });

                int liveCount = 0;
                for (DataSnapshot classSnap : classes) {
                    if (isLiveClassStatus(classSnap.child("status").getValue(String.class))) liveCount++;
                }
                boolean hasAnyLive = liveCount > 0;
                for (DataSnapshot classSnap : classes) {
                    renderClassCard(classSnap, hasAnyLive);
                }
                if (btnGenerateCode != null) {
                    btnGenerateCode.setAlpha(hasAnyLive ? 0.55f : 1.0f);
                }
                updateLiveHeader(liveCount);
                verifyLiveSessions(snapshot);
            }
            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                android.util.Log.e("TeacherDashboard", "Class list failed: " + error.getMessage());
                Toast.makeText(TeacherDashboardActivity.this, R.string.error_db, Toast.LENGTH_SHORT).show();
            }
        };
        classesRef.addValueEventListener(classesListener);
    }

    private String classDisplayName(DataSnapshot classSnap) {
        String name = classSnap.child("name").getValue(String.class);
        if (TextUtils.isEmpty(name)) name = classSnap.child("title").getValue(String.class);
        return TextUtils.isEmpty(name) ? String.valueOf(classSnap.getKey()) : name;
    }

    private void updateLiveHeader(int liveCount) {
        View header = llClassesContainer.findViewWithTag("liveSessionHeader");
        if (header == null) return;
        if (liveCount > 0 && header instanceof LinearLayout
                && ((LinearLayout) header).getChildAt(0) instanceof TextView) {
            ((TextView) ((LinearLayout) header).getChildAt(0))
                    .setText(getString(R.string.live_classes_running, liveCount));
            header.setVisibility(View.VISIBLE);
        } else {
            header.setVisibility(View.GONE);
        }
    }

    /**
     * Checks every class marked live against its session. A class whose session is missing,
     * closed or has stopped sending heartbeats is closed so it does not stay "live" forever.
     */
    private void verifyLiveSessions(DataSnapshot classesSnap) {
        if (classesSnap == null) return;
        for (DataSnapshot classSnap : classesSnap.getChildren()) {
            String classId = classSnap.getKey();
            if (TextUtils.isEmpty(classId)
                    || !isLiveClassStatus(classSnap.child("status").getValue(String.class))) {
                continue;
            }
            String code = classSnap.child("activeSessionCode").getValue(String.class);
            if (TextUtils.isEmpty(code)) {
                endStaleClass(classId, null, false);
                continue;
            }
            mDatabase.child("sessions").child(code).get().addOnSuccessListener(sessionSnap -> {
                if (!SessionLiveness.isLive(sessionSnap, System.currentTimeMillis())) {
                    endStaleClass(classId, code, sessionSnap.exists());
                }
            });
        }
    }

    private void endStaleClass(String classId, String roomCode, boolean sessionExists) {
        String guardKey = (classId != null ? classId : "") + "|" + (roomCode != null ? roomCode : "");
        if (!endingClassIds.add(guardKey)) return;
        long now = System.currentTimeMillis();
        Map<String, Object> updates = SessionLiveness.buildEndUpdates(
                classId, roomCode, SessionLiveness.END_REASON_STALE, now, sessionExists);
        if (updates.isEmpty()) {
            endingClassIds.remove(guardKey);
            return;
        }
        mDatabase.updateChildren(updates).addOnCompleteListener(task -> {
            if (task.isSuccessful() || !sessionExists) {
                endingClassIds.remove(guardKey);
                return;
            }
            // The session part may have been rejected; free the class on its own so it is not stuck live.
            Map<String, Object> classOnly = SessionLiveness.buildEndUpdates(
                    classId, roomCode, SessionLiveness.END_REASON_STALE, now, false);
            if (classOnly.isEmpty()) {
                endingClassIds.remove(guardKey);
                return;
            }
            mDatabase.updateChildren(classOnly)
                    .addOnCompleteListener(retry -> endingClassIds.remove(guardKey));
        });
    }

    private void renderClassCard(DataSnapshot snap, boolean hasAnyLive) {
        String classId = snap.getKey();
        String name = snap.child("name").exists() ? snap.child("name").getValue(String.class) : snap.child("title").getValue(String.class);
        String status = snap.child("status").getValue(String.class);
        long enrolled = snap.child("enrolledStudents").getChildrenCount();

        View card = getLayoutInflater().inflate(R.layout.item_teacher_class, llClassesList, false);
        TextView tvName = card.findViewById(R.id.tvClassName);
        TextView tvCount = card.findViewById(R.id.tvEnrolledCount);
        TextView tvBadge = card.findViewById(R.id.tvClassStatusBadge);
        TextView tvSubject = card.findViewById(R.id.tvClassSubject);
        TextView tvSchedule = card.findViewById(R.id.tvNextSchedule);
        TextView tvAnnouncement = card.findViewById(R.id.tvLatestAnnouncement);
        MaterialButton btnEnroll = card.findViewById(R.id.btnEnrollStudent);
        MaterialButton btnAnnouncement = card.findViewById(R.id.btnAnnouncement);
        MaterialButton btnSchedule = card.findViewById(R.id.btnScheduleClass);
        MaterialButton btnStart = card.findViewById(R.id.btnStartSession);
        MaterialButton btnEnd = card.findViewById(R.id.btnEndClassSession);
        MaterialButton btnDelete = card.findViewById(R.id.btnDeleteClass);
        MaterialButton btnShare = card.findViewById(R.id.btnShareClass);
        MaterialButton btnChat = card.findViewById(R.id.btnClassChat);
        android.widget.ImageButton btnEdit = card.findViewById(R.id.btnEditClass);
        View rosterToggle = card.findViewById(R.id.llStudentRosterToggle);
        LinearLayout rosterList = card.findViewById(R.id.llStudentRosterList);
        android.widget.ImageView expandArrow = card.findViewById(R.id.ivExpandArrow);

        tvName.setText(name != null ? name : classId);
        tvCount.setText(getString(R.string.label_students_enrolled, (int) enrolled));
        String subject = snap.child("subject").getValue(String.class);
        String nextSession = snap.child("nextSession").getValue(String.class);
        String announcement = snap.child("announcement").getValue(String.class);
        if (TextUtils.isEmpty(announcement) && snap.hasChild("announcements")) {
            long latestTime = 0;
            for (DataSnapshot c : snap.child("announcements").getChildren()) {
                String txt = c.child("text").getValue(String.class);
                if (TextUtils.isEmpty(txt)) txt = c.child("message").getValue(String.class);
                Long t = c.child("timestamp").getValue(Long.class);
                if (t == null) t = c.child("createdAt").getValue(Long.class);
                if (!TextUtils.isEmpty(txt)) {
                    if (t != null && t >= latestTime) {
                        latestTime = t;
                        announcement = txt;
                    } else if (announcement == null) {
                        announcement = txt;
                    }
                }
            }
        }
        String classRoomCode = snap.child("roomCode").getValue(String.class);
        
        tvSubject.setText(TextUtils.isEmpty(subject) ? "General class" : subject);
        
        if (classRoomCode != null) {
            tvSubject.setText(tvSubject.getText().toString() + " | Code: " + classRoomCode);
        }
        
        tvSchedule.setText(TextUtils.isEmpty(nextSession)
                ? getString(R.string.no_schedule)
                : getString(R.string.next_class_schedule, nextSession));
        tvAnnouncement.setText(TextUtils.isEmpty(announcement)
                ? getString(R.string.no_announcement)
                : getString(R.string.latest_announcement, announcement));

        boolean isLive = isLiveClassStatus(status);
        card.setTag(classId);
        card.setClickable(true);
        card.setFocusable(true);
        card.setOnClickListener(v -> {
            if (isLive) btnStart.performClick();
            else showEditClassDialog(classId, name);
        });
        tvBadge.setText(isLive ? R.string.status_in_session : R.string.status_idle);
        tvBadge.setTextColor(getResources().getColor(isLive ? R.color.color_live : R.color.color_idle));

        // Show/hide Start vs End buttons based on live status
        if (isLive) {
            btnStart.setVisibility(View.VISIBLE);
            btnStart.setText(getString(R.string.btn_join_class_now));
            btnEnd.setVisibility(View.VISIBLE);
        } else {
            btnStart.setVisibility(View.VISIBLE);
            btnStart.setText(getString(R.string.btn_start_class_session));
            btnStart.setAlpha(hasAnyLive ? 0.55f : 1.0f);
            btnEnd.setVisibility(View.GONE);
        }

        // Start / Join session — fetch fresh session code at click-time
        btnStart.setOnClickListener(v -> {
            if (isLive) {
                // Fetch the latest activeSessionCode directly from DB (avoids stale snapshot)
                mDatabase.child("classes").child(classId).child("activeSessionCode")
                        .get()
                        .addOnSuccessListener(codeSnap -> {
                            String sessionCode = codeSnap.getValue(String.class);
                            if (sessionCode != null) {
                                Intent intent = new Intent(TeacherDashboardActivity.this, TeacherSessionActivity.class);
                                intent.putExtra("roomCode", sessionCode);
                                intent.putExtra("classId", classId);
                                startActivity(intent);
                            } else {
                                Toast.makeText(TeacherDashboardActivity.this,
                                        "Session code not found. Please refresh.", Toast.LENGTH_SHORT).show();
                            }
                        })
                        .addOnFailureListener(e ->
                                Toast.makeText(TeacherDashboardActivity.this,
                                        "Failed to open session: " + e.getMessage(), Toast.LENGTH_SHORT).show());
            } else {
                startClassSession(classId);
            }
        });

        // End session — closes it in Firebase and returns to dashboard
        btnEnd.setOnClickListener(v -> confirmEndClassSession(classId));

        // Edit class name
        btnEdit.setOnClickListener(v -> showEditClassDialog(classId, name));

        btnEnroll.setOnClickListener(v -> showEnrollStudentDialog(classId));
        btnAnnouncement.setOnClickListener(v -> showAnnouncementDialog(classId));
        View btnQuickPost = card.findViewById(R.id.btnQuickPostAnnouncement);
        if (btnQuickPost != null) {
            btnQuickPost.setOnClickListener(v -> showAnnouncementDialog(classId));
        }
        btnSchedule.setOnClickListener(v -> showScheduleDialog(classId));
        if (btnShare != null) {
            btnShare.setOnClickListener(v -> showShareClassDialog(classId, name, classRoomCode));
        }
        if (btnChat != null) {
            btnChat.setOnClickListener(v -> {
                Intent chatIntent = new Intent(TeacherDashboardActivity.this, ClassChatActivity.class);
                chatIntent.putExtra(ClassChatActivity.EXTRA_CLASS_ID, classId);
                chatIntent.putExtra(ClassChatActivity.EXTRA_CLASS_NAME, name != null ? name : "Class Chat");
                startActivity(chatIntent);
            });
        }
        rosterToggle.setOnClickListener(v -> {
            boolean expanding = rosterList.getVisibility() != View.VISIBLE;
            rosterList.setVisibility(expanding ? View.VISIBLE : View.GONE);
            expandArrow.setRotation(expanding ? 180f : 0f);
            if (expanding) {
                expandedRosterClassIds.add(classId);
                loadEnrolledStudentRoster(classId,
                        snap.child("enrolledStudents"), rosterList);
            } else {
                expandedRosterClassIds.remove(classId);
            }
        });
        // The class list is a realtime listener, so cards are rebuilt on any change.
        // Restore the expanded roster so the teacher's view does not collapse.
        if (expandedRosterClassIds.contains(classId)) {
            rosterList.setVisibility(View.VISIBLE);
            expandArrow.setRotation(180f);
            loadEnrolledStudentRoster(classId, snap.child("enrolledStudents"), rosterList);
        }

        btnDelete.setOnClickListener(v -> confirmDeleteClass(classId, name != null ? name : classId));

        llClassesList.addView(card);
    }

    private void confirmEndClassSession(String classId) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.end_session_confirm_title)
                .setMessage(R.string.end_session_confirm_message)
                .setPositiveButton(R.string.btn_confirm, (dialog, which) -> endClassSessionFromDashboard(classId))
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void endClassSessionFromDashboard(String classId) {
        // Fetch the active session code first, then close the session
        mDatabase.child("classes").child(classId).child("activeSessionCode")
                .get()
                .addOnSuccessListener(snap -> {
                    String sessionCode = snap.getValue(String.class);
                    Map<String, Object> updates = new HashMap<>();
                    updates.put("classes/" + classId + "/activeSessionCode", null);
                    updates.put("classes/" + classId + "/status", "idle");
                    if (sessionCode != null) {
                        updates.put("sessions/" + sessionCode + "/status", "closed");
                        updates.put("sessions/" + sessionCode + "/closedAt", System.currentTimeMillis());
                        updates.put("sessions/" + sessionCode + "/updatedAt", System.currentTimeMillis());
                    }
                    // Clear saved prefs if this is the session we were tracking
                    String savedCode = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getString(PREF_ROOM_CODE, "");
                    if (sessionCode != null && sessionCode.equals(savedCode)) {
                        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                                .remove(PREF_ROOM_CODE)
                                .remove("last_class_id")
                                .apply();
                    }
                    mDatabase.updateChildren(updates)
                            .addOnSuccessListener(unused -> {
                                Toast.makeText(this, R.string.session_ended, Toast.LENGTH_SHORT).show();
                                loadTeacherClasses(); // Refresh cards to reflect idle status
                            })
                            .addOnFailureListener(e ->
                                    Toast.makeText(this, "Failed to end session: " + e.getMessage(), Toast.LENGTH_SHORT).show());
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Failed to end session: " + e.getMessage(), Toast.LENGTH_SHORT).show());
    }

    private void showEditClassDialog(String classId, String currentName) {
        android.widget.EditText input = new android.widget.EditText(this);
        input.setHint(getString(R.string.dialog_edit_class_hint));
        input.setText(currentName != null ? currentName : "");
        input.setSelection(input.getText().length()); // place cursor at end
        input.setPadding(48, 32, 48, 16);
        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_edit_class_title)
                .setView(input)
                .setPositiveButton(R.string.btn_save_profile, (dialog, which) -> {
                    String newName = input.getText().toString().trim();
                    if (android.text.TextUtils.isEmpty(newName)) {
                        Toast.makeText(this, R.string.error_empty_class_name, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    updateClassName(classId, newName);
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void updateClassName(String classId, String newName) {
        mDatabase.child("classes").child(classId).child("name").setValue(newName)
                .addOnSuccessListener(unused -> {
                    Toast.makeText(this, R.string.class_updated_success, Toast.LENGTH_SHORT).show();
                    loadTeacherClasses(); // Refresh to show updated name
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Failed to update class: " + e.getMessage(), Toast.LENGTH_SHORT).show());
    }

    private void showAnnouncementDialog(String classId) {
        EditText input = new EditText(this);
        input.setHint(R.string.dialog_announcement_hint);
        input.setMinLines(3);
        input.setMaxLines(6);
        input.setPadding(48, 24, 48, 16);
        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_announcement_title)
                .setView(input)
                .setPositiveButton("Post", (dialog, which) -> {
                    String message = input.getText().toString().trim();
                    if (TextUtils.isEmpty(message)) return;
                    FirebaseUser teacher = mAuth.getCurrentUser();
                    String announcementId = mDatabase.child("classes").child(classId)
                            .child("announcements").push().getKey();
                    if (announcementId == null) return;
                    long now = System.currentTimeMillis();
                    Map<String, Object> historyEntry = new HashMap<>();
                    historyEntry.put("message", message);
                    historyEntry.put("text", message);
                    historyEntry.put("createdAt", now);
                    historyEntry.put("timestamp", now);
                    historyEntry.put("authorId", teacher != null ? teacher.getUid() : "");
                    historyEntry.put("teacherName", teacher != null && teacher.getDisplayName() != null ? teacher.getDisplayName() : "Educator");
                    Map<String, Object> updates = new HashMap<>();
                    updates.put("classes/" + classId + "/announcement", message);
                    updates.put("classes/" + classId + "/announcementAt", now);
                    updates.put("classes/" + classId + "/lastAnnouncement", message);
                    updates.put("classes/" + classId + "/announcements/"
                            + announcementId, historyEntry);
                    mDatabase.updateChildren(updates)
                            .addOnSuccessListener(unused -> {
                                Toast.makeText(this, R.string.announcement_posted,
                                        Toast.LENGTH_SHORT).show();
                                loadTeacherClasses();
                            })
                            .addOnFailureListener(error -> Toast.makeText(this,
                                    R.string.error_db, Toast.LENGTH_SHORT).show());
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void showScheduleDialog(String classId) {
        EditText input = new EditText(this);
        input.setHint(R.string.dialog_schedule_hint);
        input.setPadding(48, 24, 48, 16);
        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_schedule_title)
                .setView(input)
                .setPositiveButton("Save", (dialog, which) -> {
                    String schedule = input.getText().toString().trim();
                    if (TextUtils.isEmpty(schedule)) return;
                    Map<String, Object> updates = new HashMap<>();
                    updates.put("nextSession", schedule);
                    updates.put("scheduleUpdatedAt", System.currentTimeMillis());
                    mDatabase.child("classes").child(classId).updateChildren(updates)
                            .addOnSuccessListener(unused -> {
                                Toast.makeText(this, R.string.schedule_saved,
                                        Toast.LENGTH_SHORT).show();
                                loadTeacherClasses();
                            })
                            .addOnFailureListener(error -> Toast.makeText(this,
                                    R.string.error_db, Toast.LENGTH_SHORT).show());
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void loadEnrolledStudentRoster(String classId, DataSnapshot enrolledSnapshot,
                                           LinearLayout rosterList) {
        rosterList.removeAllViews();
        if (!enrolledSnapshot.hasChildren()) {
            addRosterMessage(rosterList, "No students enrolled yet");
            return;
        }

        addRosterMessage(rosterList, "Loading enrolled students...");

        List<String> studentIds = new ArrayList<>();
        List<Task<DataSnapshot>> studentTasks = new ArrayList<>();
        for (DataSnapshot enrolledStudent : enrolledSnapshot.getChildren()) {
            String studentId = enrolledStudent.getKey();
            if (!TextUtils.isEmpty(studentId) && !studentIds.contains(studentId)) {
                studentIds.add(studentId);
                studentTasks.add(mDatabase.child("users").child(studentId).get());
            }
        }

        if (studentTasks.isEmpty()) {
            rosterList.removeAllViews();
            addRosterMessage(rosterList, "No students enrolled yet");
            return;
        }

        Tasks.whenAllComplete(studentTasks).addOnCompleteListener(unused -> {
            rosterList.removeAllViews();
            // Display-only dedupe: the same student must never be listed twice, even if two
            // enrollment records point at accounts with the same email. Nothing is deleted.
            Set<String> shownEmails = new HashSet<>();
            for (int i = 0; i < studentTasks.size(); i++) {
                Task<DataSnapshot> task = studentTasks.get(i);
                String studentLabel = studentIds.get(i);
                if (task.isSuccessful() && task.getResult() != null) {
                    DataSnapshot student = task.getResult();
                    String fullName = student.child("fullName").getValue(String.class);
                    String displayName = student.child("displayName").getValue(String.class);
                    String email = student.child("email").getValue(String.class);
                    if (!TextUtils.isEmpty(email)
                            && !shownEmails.add(email.trim().toLowerCase(Locale.US))) {
                        continue;
                    }
                    if (!TextUtils.isEmpty(fullName)) {
                        studentLabel = fullName;
                    } else if (!TextUtils.isEmpty(displayName)) {
                        studentLabel = displayName;
                    } else if (!TextUtils.isEmpty(email)) {
                        studentLabel = email;
                    }
                }
                addRosterStudent(classId, studentIds.get(i), rosterList, studentLabel);
            }
        });
    }

    private void addRosterMessage(LinearLayout rosterList, String message) {
        TextView text = new TextView(this);
        text.setText(message);
        text.setTextSize(13f);
        text.setTextColor(getResources().getColor(R.color.text_hint));
        text.setPadding(8, 10, 8, 10);
        rosterList.addView(text);
    }

    private void addRosterStudent(String classId, String studentId,
                                  LinearLayout rosterList, String studentLabel) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView text = new TextView(this);
        text.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        text.setText("\u2022 " + studentLabel);
        text.setTextSize(14f);
        text.setTextColor(getResources().getColor(R.color.on_background));
        text.setPadding(8, 10, 8, 10);
        MaterialButton remove = new MaterialButton(this);
        remove.setText(R.string.remove_student);
        remove.setTextSize(11f);
        String displayLabel = studentLabel;
        remove.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle(R.string.remove_student)
                .setMessage(getString(R.string.remove_student_confirm, displayLabel))
                .setPositiveButton(R.string.remove_student,
                        (dialog, which) -> removeStudentFromClass(classId, studentId))
                .setNegativeButton(R.string.btn_cancel, null)
                .show());
        row.addView(text);
        row.addView(remove);
        rosterList.addView(row);
    }

    private void removeStudentFromClass(String classId, String studentId) {
        Map<String, Object> updates = new HashMap<>();
        updates.put("classes/" + classId + "/enrolledStudents/" + studentId, null);
        updates.put("enrollments/" + studentId + "/" + classId, null);
        mDatabase.updateChildren(updates)
                .addOnSuccessListener(unused -> Toast.makeText(this,
                        R.string.student_removed, Toast.LENGTH_SHORT).show())
                .addOnFailureListener(error -> Toast.makeText(this,
                        R.string.error_db, Toast.LENGTH_SHORT).show());
    }

    private void confirmDeleteClass(String classId, String className) {
        new AlertDialog.Builder(this)
                .setTitle("Delete Class?")
                .setMessage("Are you sure you want to delete \"" + className + "\"? This will remove all student enrollments and cannot be undone.")
                .setPositiveButton("Delete", (dialog, which) -> deleteClass(classId))
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void deleteClass(String classId) {
        FirebaseUser user = mAuth.getCurrentUser();
        if (user == null) return;

        mDatabase.child("classes").child(classId)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        Map<String, Object> updates = new HashMap<>();
                        updates.put("classes/" + classId, null);
                        updates.put("users/" + user.getUid() + "/classes/" + classId, null);
                        for (DataSnapshot studentSnap : snapshot.child("enrolledStudents").getChildren()) {
                            String studentUid = studentSnap.getKey();
                            updates.put("enrollments/" + studentUid + "/" + classId, null);
                        }

                        mDatabase.updateChildren(updates)
                                .addOnSuccessListener(unused -> {
                                    Toast.makeText(TeacherDashboardActivity.this, "Class deleted successfully", Toast.LENGTH_SHORT).show();
                                    loadTeacherClasses();
                                })
                                .addOnFailureListener(e -> {
                                    Toast.makeText(TeacherDashboardActivity.this, "Delete failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                                });
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        Toast.makeText(TeacherDashboardActivity.this, R.string.error_db, Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void showEnrollStudentDialog(String classId) {
        EditText input = new EditText(this);
        input.setHint(R.string.dialog_enroll_student_hint);
        input.setPadding(48, 32, 48, 16);
        // Plain text: the teacher types an email address or a student ID / roll number.
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setSingleLine(true);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_enroll_student_title)
                .setView(input)
                .setPositiveButton(R.string.btn_enroll_student, null)
                .setNegativeButton(R.string.btn_cancel, null)
                .create();
        // Override the positive button after show() so the dialog stays open (and the button
        // disabled) while the write is in flight; a second tap cannot start a second enrollment.
        dialog.setOnShowListener(shown -> {
            android.widget.Button positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            positive.setOnClickListener(v -> {
                String typed = StudentIdentifier.trimmed(input.getText().toString());
                // Requirement 1.8: an empty or illegal identifier shows a message and runs no lookup.
                if (!StudentIdentifier.classify(typed).isValid()) {
                    Toast.makeText(this, R.string.error_enroll_identifier_invalid, Toast.LENGTH_SHORT).show();
                    return;
                }
                CharSequence originalLabel = positive.getText();
                positive.setEnabled(false);
                positive.setText(R.string.enroll_in_progress);
                enrollStudent(classId, typed, close -> {
                    if (close) {
                        dialog.dismiss();
                    } else {
                        positive.setEnabled(true);
                        positive.setText(originalLabel);
                    }
                });
            });
        });
        dialog.show();
    }

    /** Called when an enrollment attempt ends; {@code close} is true when the dialog can go away. */
    private interface EnrollCallback {
        void onFinished(boolean close);
    }

    private void finishEnroll(String flightKey, EnrollCallback callback, boolean close) {
        enrollInFlight.remove(flightKey);
        callback.onFinished(close);
    }

    /**
     * Idempotent: the record key is the student's uid, the write is a transaction that only
     * creates the entry when it is absent (the original enrolledAt is never overwritten), and the
     * student's own enrollments index is always (re)written so a missing index entry heals itself.
     */
    private void enrollStudent(String classId, String typed, EnrollCallback callback) {
        StudentIdentifier.Identifier ident = StudentIdentifier.classify(typed);
        List<StudentIdentifier.Query> queries = StudentIdentifier.queriesFor(typed);
        if (queries.isEmpty()) {
            // Not reachable from the dialog (it validates first); no lookup for an invalid identifier.
            Toast.makeText(this, R.string.error_enroll_identifier_invalid, Toast.LENGTH_SHORT).show();
            callback.onFinished(false);
            return;
        }
        String flightKey = classId + "|" + ident.value;
        if (!enrollInFlight.add(flightKey)) {
            callback.onFinished(false);
            return;
        }

        // Run every query and merge the matches by uid. Listener callbacks run on the main thread.
        Map<String, StudentIdentifier.UserMatch> matchesByUid = new LinkedHashMap<>();
        int[] pending = {queries.size()};
        boolean[] failed = {false};
        for (StudentIdentifier.Query q : queries) {
            mDatabase.child("users").orderByChild(q.field).equalTo(q.value)
                    .addListenerForSingleValueEvent(new ValueEventListener() {
                        @Override
                        public void onDataChange(@NonNull DataSnapshot snapshot) {
                            if (failed[0]) return;
                            for (DataSnapshot userSnap : snapshot.getChildren()) {
                                String uid = userSnap.getKey();
                                if (uid != null && !matchesByUid.containsKey(uid)) {
                                    matchesByUid.put(uid, new StudentIdentifier.UserMatch(
                                            uid, userSnap.child("role").getValue(String.class)));
                                }
                            }
                            if (--pending[0] == 0) {
                                onEnrollLookupDone(classId, typed, matchesByUid, flightKey, callback);
                            }
                        }

                        @Override
                        public void onCancelled(@NonNull DatabaseError error) {
                            if (failed[0]) return;
                            failed[0] = true;
                            Toast.makeText(TeacherDashboardActivity.this, R.string.error_db, Toast.LENGTH_SHORT).show();
                            finishEnroll(flightKey, callback, false);
                        }
                    });
        }
    }

    private void onEnrollLookupDone(String classId, String typed,
                                    Map<String, StudentIdentifier.UserMatch> matchesByUid,
                                    String flightKey, EnrollCallback callback) {
        // A teacher match counts as "none", so the message does not reveal that a teacher account exists.
        StudentIdentifier.Resolution resolved =
                StudentIdentifier.resolve(new ArrayList<>(matchesByUid.values()));
        if (StudentIdentifier.STATUS_NONE.equals(resolved.status)) {
            boolean lookedUpByEmail = StudentIdentifier.KIND_EMAIL.equals(StudentIdentifier.classify(typed).kind);
            String notFoundMsg = lookedUpByEmail
                    ? getString(R.string.error_student_email_not_found)
                    : getString(R.string.error_student_not_found, typed);
            Toast.makeText(this, notFoundMsg, Toast.LENGTH_SHORT).show();
            finishEnroll(flightKey, callback, false);
        } else if (StudentIdentifier.STATUS_MANY.equals(resolved.status)) {
            Toast.makeText(this, R.string.error_enroll_ambiguous, Toast.LENGTH_SHORT).show();
            finishEnroll(flightKey, callback, false);
        } else {
            writeEnrollment(classId, resolved.uid, flightKey, callback);
        }
    }

    private void writeEnrollment(String classId, String studentUid, String flightKey, EnrollCallback callback) {
        mDatabase.child("classes").child(classId).child("enrolledStudents").child(studentUid)
                .runTransaction(new Transaction.Handler() {
                    @NonNull
                    @Override
                    public Transaction.Result doTransaction(@NonNull MutableData currentData) {
                        if (currentData.getValue() != null) {
                            return Transaction.abort(); // already enrolled, keep the original record
                        }
                        Map<String, Object> record = new HashMap<>();
                        record.put("enrolledAt", System.currentTimeMillis());
                        record.put("source", "teacher");
                        currentData.setValue(record);
                        return Transaction.success(currentData);
                    }

                    @Override
                    public void onComplete(DatabaseError error, boolean committed, DataSnapshot currentData) {
                        if (error != null) {
                            Toast.makeText(TeacherDashboardActivity.this,
                                    "Enrollment failed: " + error.getMessage(), Toast.LENGTH_SHORT).show();
                            finishEnroll(flightKey, callback, false);
                            return;
                        }
                        // New or already enrolled: make sure the student's own index entry exists.
                        mDatabase.child("enrollments").child(studentUid).child(classId).setValue(true)
                                .addOnCompleteListener(task -> {
                                    if (!task.isSuccessful()) {
                                        String reason = task.getException() != null
                                                ? task.getException().getMessage() : "";
                                        Toast.makeText(TeacherDashboardActivity.this,
                                                "Enrollment failed: " + reason, Toast.LENGTH_SHORT).show();
                                        finishEnroll(flightKey, callback, false);
                                        return;
                                    }
                                    Toast.makeText(TeacherDashboardActivity.this,
                                            committed ? R.string.student_enrolled_success : R.string.error_already_enrolled,
                                            Toast.LENGTH_SHORT).show();
                                    finishEnroll(flightKey, callback, true);
                                });
                    }
                });
    }

    private void showShareClassDialog(String classId, String className, String roomCode) {
        if (TextUtils.isEmpty(roomCode)) {
            Toast.makeText(this, "Class code is not available yet.", Toast.LENGTH_SHORT).show();
            return;
        }
        final String displayClassName = !TextUtils.isEmpty(className) ? className : "VR Class";
        final String inviteLink = "https://immersivevrclassroom.web.app/join.html?code=" + roomCode;
        final String message = "Join \"" + displayClassName + "\" on VR Classroom!\n\n"
                + "Class Code: " + roomCode + "\n"
                + "Invitation Link: " + inviteLink;

        new AlertDialog.Builder(this)
                .setTitle(R.string.share_class_title)
                .setMessage(message)
                .setPositiveButton(R.string.share_class_share_via, (d, w) -> {
                    Intent sendIntent = new Intent(Intent.ACTION_SEND);
                    sendIntent.setType("text/plain");
                    sendIntent.putExtra(Intent.EXTRA_SUBJECT, "Join " + displayClassName);
                    sendIntent.putExtra(Intent.EXTRA_TEXT, message);
                    startActivity(Intent.createChooser(sendIntent, getString(R.string.share_class_title)));
                })
                .setNeutralButton(R.string.share_class_copy_code, (d, w) -> copyToClipboard("Class Code", roomCode))
                .setNegativeButton(R.string.share_class_copy_link, (d, w) -> copyToClipboard("Invitation Link", inviteLink))
                .show();
    }

    private void copyToClipboard(String label, String text) {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText(label, text));
            Toast.makeText(this, label + " copied!", Toast.LENGTH_SHORT).show();
        }
    }

    private void confirmLogout() {
        new AlertDialog.Builder(this)
                .setTitle("Logout?")
                .setMessage("Are you sure you want to sign out?")
                .setPositiveButton(R.string.btn_confirm, (dialog, which) -> signOutToLogin())
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void signOutToLogin() {
        mAuth.signOut();
        Intent intent = new Intent(TeacherDashboardActivity.this, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void loadPreviousSessions() {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) return;

        mDatabase.child("sessions")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        llPreviousMeetings.removeAllViews();
                        boolean hasMeetings = false;
                        java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("MMM dd, yyyy hh:mm a", java.util.Locale.getDefault());

                        for (DataSnapshot sessionSnapshot : snapshot.getChildren()) {
                            String status = sessionSnapshot.child("status").getValue(String.class);
                            String teacherId = sessionSnapshot.child("teacherId").getValue(String.class);
                            // The web dashboard writes "ended", the Android app writes "closed".
                            if (("closed".equals(status) || "ended".equals(status))
                                    && currentUser.getUid().equals(teacherId)) {
                                hasMeetings = true;
                                View sessionView = getLayoutInflater().inflate(R.layout.item_previous_session, llPreviousMeetings, false);
                                
                                TextView tvCode = sessionView.findViewById(R.id.tvSessionCode);
                                TextView tvDate = sessionView.findViewById(R.id.tvSessionDate);
                                TextView tvCount = sessionView.findViewById(R.id.tvParticipantCount);
                                TextView tvParticipants = sessionView.findViewById(R.id.tvSessionParticipants);

                                String code = sessionSnapshot.getKey();
                                Long createdAt = safeGetLong(sessionSnapshot.child("createdAt"));
                                
                                tvCode.setText(code);
                                if (createdAt != null) {
                                    tvDate.setText(sdf.format(new java.util.Date(createdAt)));
                                }

                                DataSnapshot historySnapshot = sessionSnapshot.child("participantHistory");
                                if (!historySnapshot.hasChildren()) {
                                    // Compatibility for sessions created before participantHistory
                                    // was introduced. Left participants remain in this snapshot.
                                    historySnapshot = sessionSnapshot.child("participants");
                                }

                                long count = historySnapshot.getChildrenCount();
                                tvCount.setText(getString(R.string.label_participants_count, count));

                                StringBuilder pNames = new StringBuilder();
                                for (DataSnapshot pSnap : historySnapshot.getChildren()) {
                                    String pName = pSnap.child("displayName").getValue(String.class);
                                    if (pName != null) {
                                        if (pNames.length() > 0) pNames.append(", ");
                                        pNames.append(pName);
                                    }
                                }
                                tvParticipants.setText(pNames.length() > 0 ? pNames.toString() : "No participants joined");

                                llPreviousMeetings.addView(sessionView);
                            }
                        }

                        if (!hasMeetings) {
                            TextView empty = new TextView(TeacherDashboardActivity.this);
                            empty.setText(R.string.no_previous_meetings);
                            empty.setPadding(8, 12, 8, 12);
                            empty.setTextColor(getResources().getColor(R.color.text_hint));
                            llPreviousMeetings.addView(empty);
                        }
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                    }
                });
    }

    @Override
    protected void onResume() {
        super.onResume();
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) return;
        mDatabase.child("users").child(currentUser.getUid()).child("fullName")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        String name = snapshot.getValue(String.class);
                        String display = (name != null && !name.isEmpty()) ? name : currentUser.getEmail();
                        tvWelcome.setText(getString(R.string.welcome_teacher) + "\n" + display);
                    }
                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {}
                });
        // The listener is detached in onStop(); loadTeacherClasses() guarantees only one stays live.
        loadTeacherClasses();
        // Periodically close live classes whose session stopped sending heartbeats.
        sweepHandler.removeCallbacks(sweepRunnable);
        sweepHandler.postDelayed(sweepRunnable, SessionLiveness.SWEEP_INTERVAL_MS);
    }

    @Override
    protected void onPause() {
        super.onPause();
        sweepHandler.removeCallbacks(sweepRunnable);
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (classesRef != null && classesListener != null) {
            classesRef.removeEventListener(classesListener);
        }
        classesListener = null;
        classesRef = null;
    }

    private Long safeGetLong(DataSnapshot snapshot) {
        if (snapshot == null || !snapshot.exists()) return null;
        Object val = snapshot.getValue();
        if (val instanceof Long) return (Long) val;
        if (val instanceof Integer) return ((Integer) val).longValue();
        if (val instanceof Double) return ((Double) val).longValue();
        if (val instanceof String) {
            try {
                return Long.parseLong((String) val);
            } catch (Exception ignored) {}
        }
        return null;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        sweepHandler.removeCallbacks(sweepRunnable);
        if (classesRef != null && classesListener != null) {
            classesRef.removeEventListener(classesListener);
        }
    }
}
