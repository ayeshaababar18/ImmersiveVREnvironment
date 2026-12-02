package com.vrclassroom.app;

import com.google.firebase.database.DataSnapshot;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Single place for the "is this class session still running?" rules.
 *
 * A teacher client writes {@link #FIELD_LAST_ACTIVE} every
 * {@link #HEARTBEAT_INTERVAL_MS} while the session is open. A session whose last activity is
 * older than {@link #STALE_THRESHOLD_MS} is treated as abandoned: it is hidden from active lists,
 * cannot be joined, and is closed by the next teacher client that notices it.
 *
 * Keep the values in sync with the SESSION_LIVENESS block in
 * Teacher-Web-Dashboard/dashboard.html, index.html and assets/teacher_dashboard.html.
 */
public final class SessionLiveness {

    /** How often the teacher client writes the heartbeat while a session is live. */
    public static final long HEARTBEAT_INTERVAL_MS = 30_000L;
    /** No heartbeat for longer than this means the session is stale (6 missed beats). */
    public static final long STALE_THRESHOLD_MS = 3 * 60_000L;
    /** How often teacher screens re-check their live classes for stale sessions. */
    public static final long SWEEP_INTERVAL_MS = 60_000L;

    public static final String FIELD_LAST_ACTIVE = "lastActiveAt";
    public static final String FIELD_TEACHER_DISCONNECTED = "teacherDisconnectedAt";
    public static final String STATUS_CLOSED = "closed";
    public static final String END_REASON_STALE = "stale_timeout";

    private SessionLiveness() {}

    /** True for the session statuses that mean "running" (same set the student home screen uses). */
    public static boolean isActiveStatus(String status) {
        if (status == null) return false;
        String normalized = status.trim().toLowerCase(Locale.US);
        return "active".equals(normalized) || "waiting".equals(normalized)
                || "live".equals(normalized) || "in_session".equals(normalized);
    }

    /** True if a class status string means it is currently marked live or in session. */
    public static boolean isLiveClassStatus(String status) {
        if (status == null) return false;
        String normalized = status.trim().toLowerCase(Locale.US);
        return "live".equals(normalized) || "in_session".equals(normalized)
                || "active".equals(normalized);
    }

    /** True if the session belongs to {@code teacherUid} (via teacherId or legacy teacherUid). */
    public static boolean isOwnedByTeacher(DataSnapshot session, String teacherUid) {
        if (session == null || teacherUid == null || teacherUid.isEmpty()) return false;
        String ownerId = session.child("teacherId").getValue(String.class);
        if (ownerId == null || ownerId.isEmpty()) {
            ownerId = session.child("teacherUid").getValue(String.class);
        }
        return teacherUid.equals(ownerId);
    }

    /** Latest of the known activity timestamps, or 0 when none is present. */
    public static long lastActiveMillis(Long lastActiveAt, Long updatedAt, Long startedAt, Long createdAt) {
        long latest = 0L;
        if (lastActiveAt != null) latest = Math.max(latest, lastActiveAt);
        if (updatedAt != null) latest = Math.max(latest, updatedAt);
        if (startedAt != null) latest = Math.max(latest, startedAt);
        if (createdAt != null) latest = Math.max(latest, createdAt);
        return latest;
    }

    /** Unknown activity time (0) is never stale, so missing data cannot end a session. */
    public static boolean isStale(long lastActiveMillis, long nowMillis) {
        return lastActiveMillis > 0 && nowMillis - lastActiveMillis > STALE_THRESHOLD_MS;
    }

    public static long lastActiveMillis(DataSnapshot session) {
        if (session == null) return 0L;
        return lastActiveMillis(
                toLong(session.child(FIELD_LAST_ACTIVE).getValue()),
                toLong(session.child("updatedAt").getValue()),
                toLong(session.child("startedAt").getValue()),
                toLong(session.child("createdAt").getValue()));
    }

    public static boolean isStale(DataSnapshot session, long nowMillis) {
        return isStale(lastActiveMillis(session), nowMillis);
    }

    /** Session exists, has a running status and is not stale. */
    public static boolean isLive(DataSnapshot session, long nowMillis) {
        return session != null && session.exists()
                && isActiveStatus(session.child("status").getValue(String.class))
                && !isStale(session, nowMillis);
    }

    /**
     * Multi-path update that ends a session and frees its class. Session paths are only included
     * when the session node exists, because writing under a missing session would fail the rules
     * and reject the whole update.
     */
    public static Map<String, Object> buildEndUpdates(String classId, String roomCode, String reason,
                                                      long now, boolean sessionExists) {
        Map<String, Object> updates = new HashMap<>();
        if (sessionExists && roomCode != null && !roomCode.isEmpty()) {
            String base = "sessions/" + roomCode + "/";
            updates.put(base + "status", STATUS_CLOSED);
            updates.put(base + "closedAt", now);
            updates.put(base + "updatedAt", now);
            updates.put(base + "endReason", reason);
        }
        if (classId != null && !classId.isEmpty()) {
            updates.put("classes/" + classId + "/status", "idle");
            updates.put("classes/" + classId + "/activeSessionCode", null);
        }
        return updates;
    }

    private static Long toLong(Object value) {
        if (value instanceof Long) return (Long) value;
        if (value instanceof Integer) return ((Integer) value).longValue();
        if (value instanceof Double) return ((Double) value).longValue();
        if (value instanceof String) {
            try {
                return Long.parseLong(((String) value).trim());
            } catch (NumberFormatException ignored) {}
        }
        return null;
    }
}
