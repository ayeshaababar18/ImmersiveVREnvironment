package com.vrclassroom.app;

// =============================================================================
// MuteWrites.java — Java twin of the `mute-writes` block in
// Teacher-Web-Dashboard/{classroom,dashboard,index}.html and assets/teacher_dashboard.html.
// =============================================================================
// Pure rules (no Android, no Firebase) for the teacher's mute, unmute and lower-hand
// writes. Each builder returns one multi-path update map for DatabaseReference.updateChildren,
// so isMuted and mutedByTeacher never disagree. The output must equal the web copy for the
// same input (app/src/test/resources/vectors/mute-writes.json):
//
//   buildMuteUpdates(...)      <-> buildMuteUpdates(roomCode, uids, muted, nowMs)
//   buildMuteAllUpdates(...)   <-> buildMuteAllUpdates(roomCode, studentUids, muted, nowMs)
//   buildLowerHandUpdates(...) <-> buildLowerHandUpdates(roomCode, uid)
//   muteAllTargets(...)        <-> muteAllTargets(participants, muted)
//
// A null value in a returned map means "delete this key" in a Firebase update.
// =============================================================================

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class MuteWrites {

    private MuteWrites() {}

    /**
     * Mute or unmute each listed student. Muting sets the Teacher_Mute_Lock and a notice time.
     * Unmuting clears the lock, keeps the legacy {@code unmutedByTeacher} flag and lowers the hand.
     */
    public static Map<String, Object> buildMuteUpdates(String roomCode, List<String> uids,
                                                       boolean muted, long nowMs) {
        String base = "sessions/" + roomCode;
        Map<String, Object> u = new LinkedHashMap<>();
        if (uids == null) return u;
        for (String uid : uids) {
            String p = base + "/participants/" + uid;
            u.put(p + "/isMuted", muted);
            u.put(p + "/mutedByTeacher", muted);
            if (muted) {
                u.put(p + "/muteNoticeAt", nowMs);
            } else {
                u.put(p + "/unmutedByTeacher", true);
                u.put(p + "/raisedHand", false);
                u.put(p + "/raisedHandAt", null);
            }
        }
        return u;
    }

    /** Same as {@link #buildMuteUpdates} plus the Session_Mute_Flag. */
    public static Map<String, Object> buildMuteAllUpdates(String roomCode, List<String> studentUids,
                                                          boolean muted, long nowMs) {
        Map<String, Object> u = buildMuteUpdates(roomCode, studentUids, muted, nowMs);
        u.put("sessions/" + roomCode + "/isMuted", muted);
        return u;
    }

    /** Lower one student's raised hand. */
    public static Map<String, Object> buildLowerHandUpdates(String roomCode, String uid) {
        Map<String, Object> u = new LinkedHashMap<>();
        u.put("sessions/" + roomCode + "/participants/" + uid + "/raisedHand", false);
        u.put("sessions/" + roomCode + "/participants/" + uid + "/raisedHandAt", null);
        return u;
    }

    /**
     * Choose the uids that "mute all" or "unmute all" writes to.
     * Mute all skips students whose trimmed, lower-cased status is "left". Unmute all returns every
     * node, so a lock written before a student left cannot come back at rejoin.
     *
     * @param participants the session's participants map, uid to node (a node may be null)
     * @return the uids sorted by code unit order, as the web copy sorts them
     */
    public static List<String> muteAllTargets(Map<String, ? extends Map<String, ?>> participants,
                                              boolean muted) {
        List<String> out = new ArrayList<>();
        if (participants == null) return out;
        for (Map.Entry<String, ? extends Map<String, ?>> e : participants.entrySet()) {
            if (!muted || !hasLeft(e.getValue())) out.add(e.getKey());
        }
        Collections.sort(out);
        return out;
    }

    private static boolean hasLeft(Map<String, ?> node) {
        if (node == null) return false;
        Object status = node.get("status");
        if (status == null) return false;
        // The web copy reads `String(p.status || '')`, so false, 0 and "" count as no status.
        if (status instanceof Boolean && !((Boolean) status)) return false;
        if (status instanceof Number && ((Number) status).doubleValue() == 0d) return false;
        return "left".equals(String.valueOf(status).trim().toLowerCase(Locale.ROOT));
    }
}
