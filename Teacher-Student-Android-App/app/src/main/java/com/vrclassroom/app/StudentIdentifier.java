package com.vrclassroom.app;

// =============================================================================
// StudentIdentifier.java — Java twin of the `enrollment` block in
// Teacher-Web-Dashboard/{dashboard,index}.html and assets/teacher_dashboard.html.
// =============================================================================
// A teacher enrolls a student by typing either an email address or a student ID /
// roll number. This class holds the pure rules (no Android, no Firebase) so they can
// be tested against the same vectors as the web copy
// (app/src/test/resources/vectors/enrollment.json):
//
//   classify(raw)               <-> classifyIdentifier(raw, isValidEmail)
//   resolve(matches)            <-> resolveStudent(users)
//   buildEnrollmentWrites(...)  <-> buildEnrollmentWrites(...)
//
// The email check is EmailValidator.isValidEmail, which (like the page's isValidEmail)
// accepts only the allowed domains.
// =============================================================================

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

public final class StudentIdentifier {

    /** Kinds returned by {@link #classify(String)}. */
    public static final String KIND_EMAIL = "email";
    public static final String KIND_STUDENT_ID = "studentId";
    public static final String KIND_INVALID = "invalid";

    /** Database child that {@link #classify(String)} tells the caller to query. */
    public static final String FIELD_EMAIL = "email";
    public static final String FIELD_ID_KEY = "universityIdKey";
    /** Legacy child on profiles saved before universityIdKey existed. */
    public static final String FIELD_ID_LEGACY = "universityId";

    /** Statuses returned by {@link #resolve(List)}. */
    public static final String STATUS_NONE = "none";
    public static final String STATUS_ONE = "one";
    public static final String STATUS_MANY = "many";

    private static final Pattern STUDENT_ID_PATTERN = Pattern.compile("^[A-Za-z0-9-]{1,64}$");
    private static final Pattern HAS_ALNUM = Pattern.compile(".*[a-z0-9].*");

    private StudentIdentifier() {}

    /** Result of {@link #classify(String)}. {@code field} is null when {@code kind} is invalid. */
    public static final class Identifier {
        public final String kind;
        public final String value;
        public final String field;

        Identifier(String kind, String value, String field) {
            this.kind = kind;
            this.value = value;
            this.field = field;
        }

        public boolean isValid() {
            return !KIND_INVALID.equals(kind);
        }
    }

    /** One user found by a lookup query. */
    public static final class UserMatch {
        public final String uid;
        public final String role;

        public UserMatch(String uid, String role) {
            this.uid = uid;
            this.role = role;
        }
    }

    /** Result of {@link #resolve(List)}. {@code uid} is set only when {@code status} is "one". */
    public static final class Resolution {
        public final String status;
        public final String uid;

        Resolution(String status, String uid) {
            this.status = status;
            this.uid = uid;
        }
    }

    /** One database lookup: {@code users.orderByChild(field).equalTo(value)}. */
    public static final class Query {
        public final String field;
        public final String value;

        Query(String field, String value) {
            this.field = field;
            this.value = value;
        }
    }

    /**
     * Same as JavaScript String.prototype.trim: removes Unicode white space, not only characters
     * up to U+0020 as String.trim() does.
     */
    static String trimLikeJs(String s) {
        int start = 0;
        int end = s.length();
        while (start < end && isJsWhitespace(s.charAt(start))) start++;
        while (end > start && isJsWhitespace(s.charAt(end - 1))) end--;
        return s.substring(start, end);
    }

    private static boolean isJsWhitespace(char c) {
        return Character.isWhitespace(c)
                || c == '\u00A0' || c == '\u2007' || c == '\u202F' || c == '\uFEFF';
    }

    /** Trims surrounding white space (as typed) without changing case. */
    public static String trimmed(String raw) {
        return raw == null ? "" : trimLikeJs(raw);
    }

    /** Trimmed and lowercased; the form used for comparison and for lookup keys. */
    public static String normalize(String raw) {
        return trimmed(raw).toLowerCase(Locale.ROOT);
    }

    /**
     * Classifies what the teacher typed. A value containing "@" is an email and must pass
     * {@link EmailValidator#isValidEmail}; anything else is a student ID of 1 to 64 letters,
     * digits and hyphens with at least one letter or digit.
     */
    public static Identifier classify(String raw) {
        String value = normalize(raw);
        if (value.isEmpty()) {
            return new Identifier(KIND_INVALID, value, null);
        }
        if (value.indexOf('@') != -1) {
            return EmailValidator.isValidEmail(value)
                    ? new Identifier(KIND_EMAIL, value, FIELD_EMAIL)
                    : new Identifier(KIND_INVALID, value, null);
        }
        return (STUDENT_ID_PATTERN.matcher(value).matches() && HAS_ALNUM.matcher(value).matches())
                ? new Identifier(KIND_STUDENT_ID, value, FIELD_ID_KEY)
                : new Identifier(KIND_INVALID, value, null);
    }

    /**
     * Decides from the users found by the queries. Only users whose role is "student" count, and
     * the same uid found by two queries counts once.
     */
    public static Resolution resolve(List<UserMatch> users) {
        Set<String> uids = new LinkedHashSet<>();
        if (users != null) {
            for (UserMatch u : users) {
                if (u == null || u.uid == null) continue;
                String role = u.role == null ? "" : trimLikeJs(u.role).toLowerCase(Locale.ROOT);
                if ("student".equals(role)) {
                    uids.add(u.uid);
                }
            }
        }
        if (uids.isEmpty()) return new Resolution(STATUS_NONE, null);
        if (uids.size() == 1) return new Resolution(STATUS_ONE, uids.iterator().next());
        return new Resolution(STATUS_MANY, null);
    }

    /**
     * The queries to run for a valid identifier, in order, without duplicates. Realtime Database
     * equalTo() is case-sensitive, so older profiles are also tried with the spellings they may
     * have stored: email as typed and lowercase; student ID by key, then legacy universityId as
     * typed (trimmed) and UPPERCASE. The caller merges the results by uid.
     *
     * @param raw what the teacher typed
     * @return an empty list when the identifier is invalid
     */
    public static List<Query> queriesFor(String raw) {
        Identifier ident = classify(raw);
        List<Query> out = new ArrayList<>();
        if (!ident.isValid()) return out;
        String typed = trimmed(raw);
        if (KIND_EMAIL.equals(ident.kind)) {
            addQuery(out, FIELD_EMAIL, typed);
            addQuery(out, FIELD_EMAIL, ident.value);
        } else {
            addQuery(out, FIELD_ID_KEY, ident.value);
            addQuery(out, FIELD_ID_LEGACY, typed);
            addQuery(out, FIELD_ID_LEGACY, typed.toUpperCase(Locale.ROOT));
        }
        return out;
    }

    private static void addQuery(List<Query> out, String field, String value) {
        if (value == null || value.isEmpty()) return;
        for (Query q : out) {
            if (q.field.equals(field) && q.value.equals(value)) return;
        }
        out.add(new Query(field, value));
    }

    /**
     * The two database writes of an enrollment, keyed by path. Paths and record shape match the
     * web copy: {@code classes/{classId}/enrolledStudents/{uid}} and {@code enrollments/{uid}/{classId}}.
     */
    public static Map<String, Object> buildEnrollmentWrites(String classId, String uid, String name,
                                                            String email, long nowMs) {
        Map<String, Object> record = new LinkedHashMap<>();
        record.put("enrolledAt", nowMs);
        record.put("name", name);
        record.put("email", email);
        Map<String, Object> writes = new LinkedHashMap<>();
        writes.put("classes/" + classId + "/enrolledStudents/" + uid, record);
        writes.put("enrollments/" + uid + "/" + classId, Boolean.TRUE);
        return writes;
    }

    /**
     * Profile fields that make a student findable by ID: {@code universityId} as typed (trimmed,
     * for display) and {@code universityIdKey} lowercase (for lookup).
     */
    public static Map<String, Object> profileFields(String rawId) {
        String typed = trimmed(rawId);
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("universityId", typed);
        fields.put("universityIdKey", typed.toLowerCase(Locale.ROOT));
        return fields;
    }
}
