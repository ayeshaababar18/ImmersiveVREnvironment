# Android Manual Testing Guide

Follow these steps to build and manually verify the Android-only features implemented in this branch.

Prerequisites
- Android Studio with SDK installed
- A connected device or emulator
- Firebase project credentials (google-services.json) present in `app/`

Build
1. Open the project in Android Studio (use `File → Open` and select the project root).
2. Let Gradle sync and the IDE download dependencies.
3. Build and run the `app` module on an emulator or physical device.

Manual verification steps
1. Registration
   - Launch the app, tap Register, create a new Teacher and Student accounts.
   - Confirm new user appears under Firebase Auth.

2. Secure Login
   - Login with created accounts. Teacher should be routed to `TeacherDashboardActivity`, student to `StudentHomeActivity`.

3. Password Reset
   - Use Forgot Password to request a reset email. Check for success toast.

4. Profile Editing
   - From Student Home, open Edit Profile, change display name, save, and verify change in Firebase `/users/{uid}`.

5. Generate Room Code & Participants
   - Login as Teacher and Generate Room Code. Confirm `/sessions/{roomCode}` is created with `participants` node.
   - Student: from Student Home tap Join Session, enter the room code, and join. Confirm `/sessions/{roomCode}/participants/{uid}` is created.

6. Mute All
   - As Teacher toggle Mute All. Verify that `/sessions/{roomCode}/isMuted` and `mutedBy`/`mutedAt` fields are updated.

7. Reconnect behavior
   - While a Student is in the JoinSessionActivity, disable network and re-enable; confirm the lightweight reconnect attempt runs and state resynchronizes.

Notes
- Unity integration is intentionally deferred. The Android app launches Unity via package `com.fyp.vrclassroom3d` when installed.
- If you encounter Gradle/wrapper issues, ensure `gradle` or the Gradle wrapper is present and executable.
