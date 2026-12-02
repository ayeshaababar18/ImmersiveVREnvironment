package com.vrclassroom.app;

import com.google.firebase.database.DataSnapshot;

import org.junit.Test;
import org.mockito.Mockito;

import java.util.Map;

import static org.junit.Assert.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Unit tests for SessionLiveness: staleness threshold, activity timestamp selection,
 * status normalisation and the multi-path "end session" update.
 */
public class SessionLivenessTest {

    private static final long NOW = 10_000_000L;

    @Test
    public void isStale_exactlyAtThreshold_isNotStale() {
        long last = NOW - SessionLiveness.STALE_THRESHOLD_MS;
        assertFalse(SessionLiveness.isStale(last, NOW));
    }

    @Test
    public void isStale_oneMillisecondPastThreshold_isStale() {
        long last = NOW - SessionLiveness.STALE_THRESHOLD_MS - 1;
        assertTrue(SessionLiveness.isStale(last, NOW));
    }

    @Test
    public void isStale_unknownActivity_isNotStale() {
        assertFalse(SessionLiveness.isStale(0L, NOW));
        assertEquals(0L, SessionLiveness.lastActiveMillis(null, null, null, null));
    }

    @Test
    public void lastActiveMillis_picksLatestTimestamp() {
        assertEquals(500L, SessionLiveness.lastActiveMillis(100L, 500L, 200L, 50L));
        assertEquals(900L, SessionLiveness.lastActiveMillis(900L, 500L, 200L, 50L));
    }

    @Test
    public void lastActiveMillis_legacySessionFallsBackToStartOrCreate() {
        assertEquals(200L, SessionLiveness.lastActiveMillis(null, null, 200L, 50L));
        assertEquals(50L, SessionLiveness.lastActiveMillis(null, null, null, 50L));
    }

    @Test
    public void isActiveStatus_normalisesCaseAndWhitespace() {
        assertTrue(SessionLiveness.isActiveStatus(" In_Session "));
        assertTrue(SessionLiveness.isActiveStatus("ACTIVE"));
        assertTrue(SessionLiveness.isActiveStatus("waiting"));
        assertTrue(SessionLiveness.isActiveStatus("live"));
        assertFalse(SessionLiveness.isActiveStatus("closed"));
        assertFalse(SessionLiveness.isActiveStatus("ended"));
        assertFalse(SessionLiveness.isActiveStatus("idle"));
        assertFalse(SessionLiveness.isActiveStatus(null));
    }

    @Test
    public void buildEndUpdates_withClassAndSession_writesBoth() {
        Map<String, Object> updates = SessionLiveness.buildEndUpdates(
                "class1", "123456", SessionLiveness.END_REASON_STALE, NOW, true);
        assertEquals("closed", updates.get("sessions/123456/status"));
        assertEquals(NOW, updates.get("sessions/123456/closedAt"));
        assertEquals(NOW, updates.get("sessions/123456/updatedAt"));
        assertEquals("stale_timeout", updates.get("sessions/123456/endReason"));
        assertEquals("idle", updates.get("classes/class1/status"));
        assertTrue(updates.containsKey("classes/class1/activeSessionCode"));
        assertNull(updates.get("classes/class1/activeSessionCode"));
    }

    @Test
    public void buildEndUpdates_withoutClassId_writesSessionOnly() {
        Map<String, Object> updates = SessionLiveness.buildEndUpdates(
                null, "123456", SessionLiveness.END_REASON_STALE, NOW, true);
        assertEquals(4, updates.size());
        for (String key : updates.keySet()) {
            assertTrue(key.startsWith("sessions/123456/"));
        }
    }

    @Test
    public void buildEndUpdates_sessionMissing_writesClassOnly() {
        Map<String, Object> updates = SessionLiveness.buildEndUpdates(
                "class1", "123456", SessionLiveness.END_REASON_STALE, NOW, false);
        assertEquals(2, updates.size());
        for (String key : updates.keySet()) {
            assertTrue(key.startsWith("classes/class1/"));
        }
    }

    @Test
    public void isLiveClassStatus_matchesLiveStatesOnly() {
        assertTrue(SessionLiveness.isLiveClassStatus("live"));
        assertTrue(SessionLiveness.isLiveClassStatus(" In_Session "));
        assertTrue(SessionLiveness.isLiveClassStatus("ACTIVE"));
        assertFalse(SessionLiveness.isLiveClassStatus("idle"));
        assertFalse(SessionLiveness.isLiveClassStatus("closed"));
        assertFalse(SessionLiveness.isLiveClassStatus("ended"));
        assertFalse(SessionLiveness.isLiveClassStatus(null));
    }

    @Test
    public void isOwnedByTeacher_checksTeacherIdAndLegacyTeacherUid() {
        DataSnapshot sessionById = mock(DataSnapshot.class);
        DataSnapshot idChild = mock(DataSnapshot.class);
        when(sessionById.child("teacherId")).thenReturn(idChild);
        when(idChild.getValue(String.class)).thenReturn("teacher-1");
        assertTrue(SessionLiveness.isOwnedByTeacher(sessionById, "teacher-1"));
        assertFalse(SessionLiveness.isOwnedByTeacher(sessionById, "teacher-2"));

        DataSnapshot sessionByLegacyUid = mock(DataSnapshot.class);
        DataSnapshot emptyIdChild = mock(DataSnapshot.class);
        DataSnapshot legacyUidChild = mock(DataSnapshot.class);
        when(sessionByLegacyUid.child("teacherId")).thenReturn(emptyIdChild);
        when(emptyIdChild.getValue(String.class)).thenReturn(null);
        when(sessionByLegacyUid.child("teacherUid")).thenReturn(legacyUidChild);
        when(legacyUidChild.getValue(String.class)).thenReturn("teacher-legacy");
        assertTrue(SessionLiveness.isOwnedByTeacher(sessionByLegacyUid, "teacher-legacy"));
        assertFalse(SessionLiveness.isOwnedByTeacher(null, "teacher-legacy"));
    }
}
