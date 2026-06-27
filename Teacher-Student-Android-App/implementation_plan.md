# Class Enrollment, Student Dashboard & Real-time Notifications

## Background

The app currently uses a manual 6-digit room code flow: the teacher generates a code, shares it externally, and students enter it to join. We need to add:

1. **Class Enrollment** — Teachers can add specific students to a "class" before starting a session
2. **Student Dashboard** — Students see their enrolled classes on login
3. **Real-time Status** — Firebase listeners detect when a class session starts
4. **Instant Notification** — Students get an in-app "Class Started" alert automatically
5. **Easy Joining** — Students tap a notification/button to join directly (no manual code entry)
6. **Fix RTDB test mode limit** — Deploy proper authenticated security rules

## Current Architecture

- **Firebase Realtime Database** — `sessions/`, `users/` nodes
- **Firebase Auth** — Email/password with `teacher`/`student` roles stored at `users/{uid}/role`
- **Session flow**: Teacher generates 6-digit code → writes to `sessions/{code}` → student manually enters code → joins as participant
- **Database URL**: `immersivevrclassroom-default-rtdb.firebaseio.com`

---

## Proposed Changes

### 1. Firebase RTDB — New Database Schema

We add two new top-level nodes: `classes/` and `enrollments/`.

```
classes/
  {classId}/
    name: "Physics 101"
    teacherId: "uid_teacher"
    createdAt: 1234567890
    activeSessionCode: null | "123456"   ← set when teacher starts session
    status: "idle" | "in_session"

enrollments/
  {studentUid}/
    {classId}: true                      ← denormalized index for fast student lookups

users/{uid}/
  ... (existing fields)
  classes/                               ← teacher's classes
    {classId}: true
```

**Why this structure?**
- `enrollments/{studentUid}` allows a single read to get all classes for a student
- `classes/{classId}/activeSessionCode` + `status` is the "live wire" the student listens to
- The existing `sessions/` node is untouched — room code flow still works exactly as before

---

### 2. Fix RTDB Test Mode Rules

#### [MODIFY] [database.rules.json](file:///home/mujtaba/Projects/ImmersiveVREnvironment/Teacher-Student-Android-App/database.rules.json)

Deploy proper security rules that replace the test-mode expiring rules:

```json
{
  "rules": {
    "users": {
      "$uid": {
        ".read": "auth != null",
        ".write": "auth.uid === $uid"
      }
    },
    "sessions": {
      ".read": "auth != null",
      ".write": "auth != null"
    },
    "classes": {
      "$classId": {
        ".read": "auth != null",
        ".write": "auth != null && (
          !data.exists() || 
          data.child('teacherId').val() === auth.uid
        )"
      }
    },
    "enrollments": {
      "$studentUid": {
        ".read": "auth != null",
        ".write": "auth != null"
      }
    }
  }
}
```

> [!IMPORTANT]
> This replaces any time-limited test rules with permanent authenticated rules. All reads/writes require `auth != null`, and class ownership is enforced.

---

### 3. Teacher Dashboard — Class Management & Student Enrollment

#### [MODIFY] [TeacherDashboardActivity.java](file:///home/mujtaba/Projects/ImmersiveVREnvironment/Teacher-Student-Android-App/app/src/main/java/com/vrclassroom/app/TeacherDashboardActivity.java)

Add the following features **above** the existing session code card:

- **"Create Class"** button + dialog — prompts for class name, writes to `classes/{pushId}`
- **Class list** — shows teacher's classes with an "Enroll Student" button per class
- **"Enroll Student"** dialog — enter student email → look up UID in `users/` → write to `enrollments/{studentUid}/{classId}` and `classes/{classId}/enrolledStudents/{studentUid}`
- **"Start Class Session"** — when generating a room code, teacher can optionally link it to a class, which sets `classes/{classId}/activeSessionCode` and `status: "in_session"` — this triggers all enrolled students' listeners
- **"End Session"** — also clears `classes/{classId}/activeSessionCode` and sets `status: "idle"`

The existing room code generation, mute/unmute, participants, VR launch, and session history logic remain **untouched**.

#### [MODIFY] [activity_teacher_dashboard.xml](file:///home/mujtaba/Projects/ImmersiveVREnvironment/Teacher-Student-Android-App/app/src/main/res/layout/activity_teacher_dashboard.xml)

Add a "My Classes" section at the top with:
- A `MaterialCardView` containing a "My Classes" header + "Create Class" button
- A `LinearLayout` (`llClassesList`) for dynamically added class cards
- Each class card has: class name, enrolled count, "Enroll Student" button, and "Start Session" button

---

### 4. Student Dashboard — Enrolled Classes & Real-time Listeners

#### [MODIFY] [StudentHomeActivity.java](file:///home/mujtaba/Projects/ImmersiveVREnvironment/Teacher-Student-Android-App/app/src/main/java/com/vrclassroom/app/StudentHomeActivity.java)

Add the following **above** the manual room code card:

- **"My Classes" section** — on login, read `enrollments/{studentUid}` → for each `classId`, attach a `ValueEventListener` on `classes/{classId}`
- **Real-time listener** — when `classes/{classId}/status` changes to `"in_session"`, show a prominent **"Class Started!"** notification banner with a "Join Now" button
- **"Join Now" action** — reads `classes/{classId}/activeSessionCode`, auto-fills the room code, and calls the existing `verifyRoomCode()` flow (or directly calls `autoJoinAsParticipant()`)
- The existing manual room code entry remains as a fallback

#### [MODIFY] [activity_student_home.xml](file:///home/mujtaba/Projects/ImmersiveVREnvironment/Teacher-Student-Android-App/app/src/main/res/layout/activity_student_home.xml)

Add above `cardJoinSession`:
- A "My Classes" `MaterialCardView` with a `LinearLayout` (`llMyClasses`) for enrolled class items
- Each item shows: class name, teacher name, status indicator (idle/in-session), and "Join" button (enabled only when in-session)

#### [NEW] [item_enrolled_class.xml](file:///home/mujtaba/Projects/ImmersiveVREnvironment/Teacher-Student-Android-App/app/src/main/res/layout/item_enrolled_class.xml)

Layout for each class card in the student's list — class name, teacher name, status badge, "Join Now" button.

#### [NEW] [item_teacher_class.xml](file:///home/mujtaba/Projects/ImmersiveVREnvironment/Teacher-Student-Android-App/app/src/main/res/layout/item_teacher_class.xml)

Layout for each class card in the teacher's list — class name, student count, action buttons.

---

### 5. String Resources

#### [MODIFY] [strings.xml](file:///home/mujtaba/Projects/ImmersiveVREnvironment/Teacher-Student-Android-App/app/src/main/res/values/strings.xml)

Add new strings for:
- Class management: "My Classes", "Create Class", "Class Name", "Enroll Student", etc.
- Notifications: "Class Started!", "Join Now", "is now in session"
- Validation: "Student not found", "Already enrolled", etc.

### 6. Color Resources

#### [MODIFY] [colors.xml](file:///home/mujtaba/Projects/ImmersiveVREnvironment/Teacher-Student-Android-App/app/src/main/res/values/colors.xml)

Add:
- `color_live` (green) — for "in session" status indicator
- `color_idle` (grey) — for "idle" status

---

### 7. Manifest

#### [MODIFY] [AndroidManifest.xml](file:///home/mujtaba/Projects/ImmersiveVREnvironment/Teacher-Student-Android-App/app/src/main/AndroidManifest.xml)

No new activities needed — all features are added to existing screens.

---

## What Stays Untouched

- **LoginActivity** / **RegisterActivity** — routing logic unchanged
- **JoinSessionActivity** — legacy code, still works
- **ProfileEditActivity** / **ForgotPasswordActivity** — unaffected
- **UnityBridge** / **VrScaniverseActivity** — unaffected
- **Existing room code flow** — fully preserved as manual fallback
- **Mute/unmute, participants, raise hand** — all existing session features unchanged

## Verification Plan

### Automated Tests
- Build the project: `./gradlew assembleDebug`
- Run existing tests: `./gradlew test` to verify nothing breaks

### Manual Verification
- Teacher flow: Create class → Enroll student → Start session → Verify student sees notification
- Student flow: Log in → See enrolled classes → See "Class Started" when teacher starts → Tap "Join Now"
- Legacy flow: Verify manual room code entry still works
- Deploy RTDB rules via `firebase deploy --only database`
