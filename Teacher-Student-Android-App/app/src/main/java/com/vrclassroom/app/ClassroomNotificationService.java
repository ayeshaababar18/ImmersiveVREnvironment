package com.vrclassroom.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Background foreground-service that keeps listening to Firebase Realtime Database
 * for class announcements, live class starts, and new enrollments even when the
 * app UI is closed or in the background.
 */
public class ClassroomNotificationService extends Service {

    private static final String BG_CHANNEL_ID = "vr_classroom_bg_sync";
    private static final int FOREGROUND_ID = 4101;

    private DatabaseReference mDatabase;
    private DatabaseReference enrollmentRef;
    private ValueEventListener enrollmentListener;
    private final Map<String, DatabaseReference> classRefs = new HashMap<>();
    private final Map<String, ValueEventListener> classListeners = new HashMap<>();

    private final Set<String> knownEnrolledClassIds = new HashSet<>();
    private final Map<String, String> lastClassStatuses = new HashMap<>();
    private final Map<String, String> lastClassAnnouncements = new HashMap<>();
    private boolean enrollmentsInitialLoaded = false;

    public static void start(Context context) {
        if (context == null) return;
        Intent intent = new Intent(context, ClassroomNotificationService.class);
        ContextCompat.startForegroundService(context, intent);
    }

    public static void stop(Context context) {
        if (context == null) return;
        context.stopService(new Intent(context, ClassroomNotificationService.class));
    }

    @Override
    public void onCreate() {
        super.onCreate();
        ClassroomNotificationHelper.ensureChannel(this);
        ensureBackgroundChannel();
        startForeground(FOREGROUND_ID, buildForegroundNotification());
        mDatabase = FirebaseDatabase.getInstance().getReference();
        attachListeners();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (enrollmentListener == null) {
            attachListeners();
        }
        return START_STICKY;
    }

    private void ensureBackgroundChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null && manager.getNotificationChannel(BG_CHANNEL_ID) == null) {
                NotificationChannel channel = new NotificationChannel(
                        BG_CHANNEL_ID,
                        "Classroom Background Sync",
                        NotificationManager.IMPORTANCE_MIN
                );
                channel.setShowBadge(false);
                channel.setDescription("Keeps classroom notifications active in the background");
                manager.createNotificationChannel(channel);
            }
        }
    }

    private Notification buildForegroundNotification() {
        Intent intent = new Intent(this, StudentHomeActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pendingIntent = PendingIntent.getActivity(this, 0, intent, flags);

        return new NotificationCompat.Builder(this, BG_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle(getString(R.string.app_name))
                .setContentText("Listening for class updates")
                .setPriority(NotificationCompat.PRIORITY_MIN)
                .setOngoing(true)
                .setSilent(true)
                .setContentIntent(pendingIntent)
                .build();
    }

    private void attachListeners() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || mDatabase == null) {
            stopSelf();
            return;
        }
        detachListeners();

        enrollmentRef = mDatabase.child("enrollments").child(user.getUid());
        enrollmentListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                Set<String> currentIds = new HashSet<>();
                for (DataSnapshot entry : snapshot.getChildren()) {
                    String classId = entry.getKey();
                    if (!TextUtils.isEmpty(classId)) {
                        currentIds.add(classId);
                        if (enrollmentsInitialLoaded && !knownEnrolledClassIds.contains(classId)) {
                            notifyNewEnrollment(classId);
                        }
                        knownEnrolledClassIds.add(classId);
                        if (!classListeners.containsKey(classId)) {
                            attachClassListener(classId);
                        }
                    }
                }

                // Remove listeners for classes no longer enrolled
                Set<String> existingKeys = new HashSet<>(classListeners.keySet());
                for (String cid : existingKeys) {
                    if (!currentIds.contains(cid)) {
                        DatabaseReference ref = classRefs.remove(cid);
                        ValueEventListener l = classListeners.remove(cid);
                        if (ref != null && l != null) ref.removeEventListener(l);
                        knownEnrolledClassIds.remove(cid);
                        lastClassStatuses.remove(cid);
                        lastClassAnnouncements.remove(cid);
                    }
                }
                enrollmentsInitialLoaded = true;
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        enrollmentRef.addValueEventListener(enrollmentListener);
    }

    private void attachClassListener(String classId) {
        DatabaseReference ref = mDatabase.child("classes").child(classId);
        ValueEventListener listener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snap) {
                if (!snap.exists()) return;
                String className = snap.child("name").exists()
                        ? snap.child("name").getValue(String.class)
                        : snap.child("title").getValue(String.class);
                if (TextUtils.isEmpty(className)) className = "Class";

                // 1. Check live status transition
                String rawStatus = snap.child("status").getValue(String.class);
                String sessionCode = snap.child("activeSessionCode").getValue(String.class);
                if (TextUtils.isEmpty(sessionCode)) {
                    sessionCode = snap.child("roomCode").getValue(String.class);
                }
                boolean isLive = SessionLiveness.isLiveClassStatus(rawStatus) && !TextUtils.isEmpty(sessionCode);
                String prevStatus = lastClassStatuses.get(classId);
                if (prevStatus == null) {
                    lastClassStatuses.put(classId, isLive ? "in_session" : "idle");
                } else {
                    if (isLive && !"in_session".equals(prevStatus)) {
                        String liveMsg = getString(R.string.notification_class_started_message, className);
                        ClassroomNotificationHelper.show(
                                ClassroomNotificationService.this,
                                ("live_" + classId).hashCode(),
                                "🔴 " + className + " is Live",
                                liveMsg);
                    }
                    lastClassStatuses.put(classId, isLive ? "in_session" : "idle");
                }

                // 2. Check announcement updates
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

                String prevAnnouncement = lastClassAnnouncements.get(classId);
                if (prevAnnouncement == null) {
                    lastClassAnnouncements.put(classId, announcement != null ? announcement : "");
                } else if (!TextUtils.isEmpty(announcement) && !announcement.equals(prevAnnouncement)) {
                    lastClassAnnouncements.put(classId, announcement);
                    ClassroomNotificationHelper.show(
                            ClassroomNotificationService.this,
                            ("ann_" + classId).hashCode(),
                            "📢 " + className + " Announcement",
                            announcement);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        classRefs.put(classId, ref);
        classListeners.put(classId, listener);
        ref.addValueEventListener(listener);
    }

    private void notifyNewEnrollment(String classId) {
        mDatabase.child("classes").child(classId).child("name")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        String className = snapshot.getValue(String.class);
                        if (TextUtils.isEmpty(className)) className = "a new class";
                        ClassroomNotificationHelper.show(
                                ClassroomNotificationService.this,
                                ("enroll_" + classId).hashCode(),
                                "🎓 New Class Enrollment",
                                "You have been enrolled in " + className + ".");
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {}
                });
    }

    private void detachListeners() {
        if (enrollmentRef != null && enrollmentListener != null) {
            enrollmentRef.removeEventListener(enrollmentListener);
        }
        enrollmentRef = null;
        enrollmentListener = null;

        for (Map.Entry<String, DatabaseReference> entry : classRefs.entrySet()) {
            ValueEventListener l = classListeners.get(entry.getKey());
            if (l != null) entry.getValue().removeEventListener(l);
        }
        classRefs.clear();
        classListeners.clear();
    }

    @Override
    public void onDestroy() {
        detachListeners();
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
