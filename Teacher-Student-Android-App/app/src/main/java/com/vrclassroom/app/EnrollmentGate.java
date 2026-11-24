package com.vrclassroom.app;

// =============================================================================
// EnrollmentGate.java - the join gate (Requirements 1.11, 1.12).
// =============================================================================
// A student may join a class session only if classes/{classId}/enrolledStudents/{uid}
// exists. A session with no classId (an ad-hoc session) stays joinable.
//
// canJoin is pure so it can be unit tested without Firebase. check performs the one
// read and reports the decision; callers must not write any participant node until
// the callback reports allowed == true.
// =============================================================================

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.firebase.database.FirebaseDatabase;

import java.util.Collections;
import java.util.Set;

public final class EnrollmentGate {

    /** Receives the result of {@link #check(String, String, Callback)}. */
    public interface Callback {
        /** The decision. When {@code allowed} is false the caller must write nothing. */
        void onResult(boolean allowed);

        /** The enrollment record could not be read. The caller must not join. */
        void onError(@NonNull Exception error);
    }

    private EnrollmentGate() {}

    /**
     * True when {@code classId} is null or empty (the session has no class); otherwise true
     * only if {@code uid} is in {@code enrolledUids}.
     */
    public static boolean canJoin(@Nullable String classId, @Nullable Set<String> enrolledUids,
                                  @Nullable String uid) {
        if (classId == null || classId.isEmpty()) return true;
        if (uid == null || enrolledUids == null) return false;
        return enrolledUids.contains(uid);
    }

    /**
     * Reads {@code classes/{classId}/enrolledStudents/{uid}} and reports whether the join is
     * allowed. A session without a class is allowed without a read.
     */
    public static void check(@Nullable String classId, @Nullable String uid,
                             @NonNull Callback callback) {
        if (classId == null || classId.isEmpty()) {
            callback.onResult(true);
            return;
        }
        if (uid == null || uid.isEmpty()) {
            callback.onResult(false);
            return;
        }
        FirebaseDatabase.getInstance().getReference()
                .child("classes").child(classId)
                .child("enrolledStudents").child(uid)
                .get()
                .addOnSuccessListener(snapshot -> {
                    Set<String> enrolled = snapshot.exists()
                            ? Collections.singleton(uid)
                            : Collections.<String>emptySet();
                    callback.onResult(canJoin(classId, enrolled, uid));
                })
                .addOnFailureListener(callback::onError);
    }
}
