package com.vrclassroom.app;

// =============================================================================
// MuteLock.java — Student side of the teacher mute lock, shared with the web pages
// =============================================================================
// Java twin of the `join-data` and `hand-state` blocks in vr_classroom.html and
// student.html (buildJoinData, buildLeaveUpdates). Both read the same vectors
// (join-data.json).
//
// Rules:
//   - Only the boolean true counts as a lock, in the existing node or in the
//     session mute flag. Any other value (string "true", null, missing) is not a lock.
//   - A join keeps the lock (isMuted and mutedByTeacher both follow it) and
//     resets raisedHand, raisedHandAt and inVR.
//   - A leave clears raisedHand, raisedHandAt and inVR.
// =============================================================================

import com.google.firebase.database.DataSnapshot;

import java.util.HashMap;
import java.util.Map;

public final class MuteLock {

    private MuteLock() { }

    /** True only for the boolean true. Twin of the `=== true` checks in the page. */
    public static boolean isTrue(Object value) {
        return Boolean.TRUE.equals(value);
    }

    /**
     * Twin of buildJoinData(existingNode, sessionMuted, base).
     * {@code existingNode} and {@code base} may be null. The result is a new map.
     */
    public static Map<String, Object> buildJoinData(Map<String, Object> existingNode,
                                                    Object sessionMuted,
                                                    Map<String, Object> base) {
        boolean keepLock = (existingNode != null && isTrue(existingNode.get("mutedByTeacher")))
                || isTrue(sessionMuted);
        Map<String, Object> d = new HashMap<>();
        if (base != null) d.putAll(base);
        d.put("isMuted", keepLock);
        d.put("mutedByTeacher", keepLock);
        d.put("raisedHand", false);
        d.put("raisedHandAt", null);
        d.put("inVR", false);
        return d;
    }

    /**
     * The lock and presence fields a join must write, computed from the participant
     * node that exists now (may be null or absent) and the session mute flag (may be null).
     */
    public static Map<String, Object> initialFor(DataSnapshot existing, Boolean sessionMuted) {
        Map<String, Object> existingNode = null;
        if (existing != null && existing.exists()) {
            existingNode = new HashMap<>();
            existingNode.put("mutedByTeacher", existing.child("mutedByTeacher").getValue());
        }
        return buildJoinData(existingNode, sessionMuted, null);
    }

    /** Fields (relative to the participant node) that a leave or a lost connection clears. */
    public static Map<String, Object> leaveFields() {
        Map<String, Object> f = new HashMap<>();
        f.put("raisedHand", false);
        f.put("raisedHandAt", null);
        f.put("inVR", false);
        return f;
    }

    /** Twin of buildLeaveUpdates(roomCode, uid, nowMs): multi-path update from the database root. */
    public static Map<String, Object> leaveUpdates(String roomCode, String uid) {
        String p = "sessions/" + roomCode + "/participants/" + uid;
        Map<String, Object> u = new HashMap<>();
        for (Map.Entry<String, Object> e : leaveFields().entrySet()) {
            u.put(p + "/" + e.getKey(), e.getValue());
        }
        return u;
    }
}
