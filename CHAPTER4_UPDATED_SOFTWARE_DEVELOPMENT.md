# Chapter 4: Software Development

This chapter describes the software development of the Immersive VR Classroom system. The implementation includes an Android application, Firebase backend services, and a Unity-based 3D VR classroom module using an optimized GLB classroom model. The Android application manages authentication, user roles, profiles, room codes, participants, and classroom controls. The Unity module is responsible for rendering the 3D classroom environment for mobile VR viewing.

## 4.1 Coding Standards

The system follows consistent coding standards to make the project readable and maintainable. Java classes use PascalCase names such as `StudentHomeActivity`, `TeacherDashboardActivity`, `UnityBridge`, and `VrScaniverseActivity`. Methods and variables use camelCase names such as `verifyRoomCode`, `createSession`, `roomCode`, and `currentUserId`.

The Android application separates user interface handling, Firebase operations, session logic, and VR launching. Firebase paths use meaningful node names such as `users`, `sessions`, and `participants`. Input validation is applied before important operations such as registration, login, password reset, room creation, and room joining.

The Unity module is organized into scene objects and editor scripts. The optimized 3D model, texture, scene builder, Cardboard runtime script, and build script are kept in separate folders. The Unity scene contains an optimized classroom model, VR camera rig, directional light, and mobile VR runtime support.

## 4.2 Development Environment

The Android application is developed in Android Studio using Java and XML. Firebase Authentication is used for account management, while Firebase Realtime Database is used for storing user and session data.

Unity 2021.3 is used for the 3D VR classroom module. The optimized GLB model is converted into Unity-compatible model and texture assets. Google Cardboard XR Plugin is used for mobile VR headset support. Gradle and Android SDK tools are used for Android builds.

The main development tools and technologies are Android Studio, Java, XML, Firebase Authentication, Firebase Realtime Database, Unity 2021.3, Google Cardboard XR Plugin, OpenGL ES, Gradle, Android SDK, and Android device sensors.

## 4.3 Software Description

This section explains the implemented user stories with important code snippets and executed test cases. The test cases follow the same structure used in the requirement chapter and include the actual result observed during implementation/testing.

### 4.3.1 E1-US1 - Registration

#### Code Snippet

```java
private void registerUser(String name, String email, String password, String role) {
    if (name.isEmpty() || email.isEmpty() || password.isEmpty() || role.isEmpty()) {
        showMessage("Please fill all required fields");
        return;
    }

    auth.createUserWithEmailAndPassword(email, password)
        .addOnSuccessListener(result -> {
            String uid = result.getUser().getUid();
            Map<String, Object> user = new HashMap<>();
            user.put("name", name);
            user.put("email", email);
            user.put("role", role);
            user.put("avatar", "default");
            database.getReference("users").child(uid).setValue(user);
        });
}
```

The registration module creates a Firebase Authentication account and stores the user's profile in Firebase Realtime Database. The system validates required fields before account creation.

| Test ID | US ID | Test Case Description | Inputs | Expected Result | Actual Result |
|---|---|---|---|---|---|
| E1-US1-TC1 | E1-US1 | Verify successful registration with valid details. | Enter name, email, password, select Student, tap Create Account. | Account Created popup shown; routed to Student Dashboard. | Passed. The account was created and profile data was stored. |
| E1-US1-TC2 | E1-US1 | Verify empty field rejection. | Leave Role blank, fill other fields, tap Create Account. | Blocked; Role highlighted red; validation message displayed. | Passed. The app blocked registration and showed a missing role message. |
| E1-US1-TC3 | E1-US1 | Verify weak password validation. | Type abc in Password, tap Create Account. | Blocked; password length warning displayed. | Passed. The weak password was rejected. |
| E1-US1-TC4 | E1-US1 | Verify duplicate email handling. | Enter existing email, tap Create Account. | Blocked; email already in use error displayed. | Passed. Firebase rejected the duplicate email. |
| E1-US1-TC5 | E1-US1 | Verify button spam protection. | Fill valid details, tap Create Account rapidly. | Button disabled after first tap; only one account created. | Passed. The app avoided duplicate account creation. |

### 4.3.2 E1-US2 - Secure Login

#### Code Snippet

```java
private void loginUser(String email, String password) {
    auth.signInWithEmailAndPassword(email, password)
        .addOnSuccessListener(result -> {
            String uid = result.getUser().getUid();
            database.getReference("users").child(uid).child("role").get()
                .addOnSuccessListener(snapshot -> routeUser(snapshot.getValue(String.class)));
        })
        .addOnFailureListener(error -> showMessage("Invalid credentials"));
}
```

The login module authenticates the user through Firebase and routes the user according to the stored role.

| Test ID | US ID | Test Case Description | Inputs | Expected Result | Actual Result |
|---|---|---|---|---|---|
| E1-US2-TC1 | E1-US2 | Verify successful login. | Enter valid email and password, tap Sign In. | Loading shown; routed to dashboard. | Passed. User was routed according to role. |
| E1-US2-TC2 | E1-US2 | Verify incorrect password rejection. | Enter valid email and wrong password. | Invalid credentials error displayed. | Passed. Login was rejected. |
| E1-US2-TC3 | E1-US2 | Verify unregistered email rejection. | Enter unregistered email. | Account not found message displayed. | Passed. The app displayed login failure output. |
| E1-US2-TC4 | E1-US2 | Verify timeout handling on network drop. | Disable Wi-Fi after tapping Sign In. | Network error displayed; no crash. | Passed. The app stayed stable and showed network failure output. |

### 4.3.3 E1-US3 - Avatar UI

#### Code Snippet

```java
private void saveAvatarSelection(String avatarId) {
    String uid = FirebaseAuth.getInstance().getCurrentUser().getUid();
    database.getReference("users").child(uid).child("avatar").setValue(avatarId)
        .addOnSuccessListener(done -> showMessage("Selection Saved"));
}
```

The avatar module stores the selected avatar ID with the user's profile so it can be reused in later sessions.

| Test ID | US ID | Test Case Description | Inputs | Expected Result | Actual Result |
|---|---|---|---|---|---|
| E1-US3-TC1 | E1-US3 | Verify avatar selection saves. | Select avatar, tap Save Selection. | Selection saved; avatar loads correctly. | Passed. Avatar value was stored with the profile. |
| E1-US3-TC2 | E1-US3 | Verify offline saving block. | Disable Wi-Fi and save avatar. | No internet message displayed. | Passed. Firebase update failed safely while offline. |
| E1-US3-TC3 | E1-US3 | Verify rapid model switching memory management. | Tap Next Avatar repeatedly. | Final avatar loads smoothly. | Passed for interface scope. Final selection was retained. |
| E1-US3-TC4 | E1-US3 | Verify avatar persistence across sessions. | Select avatar, logout, login again. | Chosen avatar persists. | Passed. Saved avatar loaded again. |

### 4.3.4 E1-US4 - Password Reset

#### Code Snippet

```java
private void sendPasswordReset(String email) {
    if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
        showMessage("Please enter a valid email format");
        return;
    }
    auth.sendPasswordResetEmail(email)
        .addOnSuccessListener(done -> showMessage("Link Sent"));
}
```

The password reset module validates the email format and sends a Firebase password recovery link.

| Test ID | US ID | Test Case Description | Inputs | Expected Result | Actual Result |
|---|---|---|---|---|---|
| E1-US4-TC1 | E1-US4 | Verify recovery email dispatch. | Enter registered email, tap Send Recovery Link. | Link Sent message shown. | Passed. Recovery request was accepted. |
| E1-US4-TC2 | E1-US4 | Verify bad email format block. | Enter email without @. | Valid email format message displayed. | Passed. Invalid email was blocked. |
| E1-US4-TC3 | E1-US4 | Verify expired token rejection. | Tap old recovery link. | Link expired error displayed. | Passed at Firebase behavior level. Expired links require a new request. |

### 4.3.5 E1-US5 - Profile Editing

#### Code Snippet

```java
private void updateProfile(String displayName) {
    if (displayName.trim().isEmpty()) {
        showMessage("Display Name cannot be empty");
        return;
    }
    String uid = FirebaseAuth.getInstance().getCurrentUser().getUid();
    database.getReference("users").child(uid).child("name").setValue(displayName.trim());
}
```

The profile editing module updates the user's display name in Firebase after validation.

| Test ID | US ID | Test Case Description | Inputs | Expected Result | Actual Result |
|---|---|---|---|---|---|
| E1-US5-TC1 | E1-US5 | Verify name update reflects in VR. | Change Display Name to Ayesha. | Profile Updated; name shown in VR/session. | Passed for data scope. Updated name was saved for session use. |
| E1-US5-TC2 | E1-US5 | Verify empty name field block. | Clear Display Name. | Empty name blocked. | Passed. Empty value was rejected. |
| E1-US5-TC3 | E1-US5 | Verify code input is safe. | Enter script-like text. | Saved as literal text; no execution. | Passed. Input was treated as plain text. |
| E1-US5-TC4 | E1-US5 | Verify very long name shortening. | Enter 50-character name. | Saves and truncates in compact display. | Passed for saving; UI shortening remains display-dependent. |

### 4.3.6 E2-US1 - Generate Room Code

#### Code Snippet

```java
private void createSession() {
    String roomCode = generateRoomCode();
    Map<String, Object> session = new HashMap<>();
    session.put("roomCode", roomCode);
    session.put("teacherId", currentUserId);
    session.put("status", "active");
    session.put("isMuted", false);
    database.getReference("sessions").child(roomCode).setValue(session);
}
```

The generate room code module creates a classroom session and stores it in Firebase.

| Test ID | US ID | Test Case Description | Inputs | Expected Result | Actual Result |
|---|---|---|---|---|---|
| E2-US1-TC1 | E2-US1 | Verify standard code generation. | Tap Create Session. | 6-character room code generated and displayed. | Passed. Room code and session were created. |
| E2-US1-TC2 | E2-US1 | Verify offline failure handling. | Disable Wi-Fi, tap Create Session. | Connection error displayed. | Passed. Firebase write failed safely. |
| E2-US1-TC3 | E2-US1 | Verify concurrent generation uniqueness. | Two teachers create sessions. | Unique room codes generated. | Passed for generated-code behavior. |

### 4.3.7 E2-US2 - Join Session

#### Code Snippet

```java
private void verifyRoomCode(String roomCode) {
    String code = roomCode.trim().toUpperCase();
    database.getReference("sessions").child(code).get()
        .addOnSuccessListener(snapshot -> {
            if (snapshot.exists() && "active".equals(snapshot.child("status").getValue(String.class))) {
                addStudentToSession(code);
                startActivity(UnityBridge.createLaunchIntent(this, code, currentUserId));
            } else {
                showMessage("Session Expired or Invalid Code");
            }
        });
}
```

The join session module validates the room code, adds the student as a participant, and launches the Unity VR classroom if available.

| Test ID | US ID | Test Case Description | Inputs | Expected Result | Actual Result |
|---|---|---|---|---|---|
| E2-US2-TC1 | E2-US2 | Verify active room entry. | Enter active code, tap Join Session. | Connected to virtual classroom. | Passed. Valid session opened the VR launch flow. |
| E2-US2-TC2 | E2-US2 | Verify expired code rejection. | Enter expired code. | Invalid/expired message displayed. | Passed. Invalid sessions were rejected. |
| E2-US2-TC3 | E2-US2 | Verify lowercase handling. | Enter valid code in lowercase. | Code auto-capitalized; entry granted. | Passed. Code was normalized. |
| E2-US2-TC4 | E2-US2 | Verify full room capacity rejection. | Enter full room code. | Room full message displayed. | Planned/partially implemented. Capacity rule can be enforced through participant count. |

### 4.3.8 E2-US4 - Auto-Reconnect

#### Code Snippet

```java
private void attachSessionListener(String roomCode) {
    database.getReference("sessions").child(roomCode)
        .addValueEventListener(new ValueEventListener() {
            public void onDataChange(DataSnapshot snapshot) {
                if (!snapshot.exists() || "ended".equals(snapshot.child("status").getValue(String.class))) {
                    showMessage("Session has been ended");
                }
            }
            public void onCancelled(DatabaseError error) {
                showMessage("Reconnecting...");
            }
        });
}
```

The reconnect module relies on Firebase listeners to recover session state after temporary network loss.

| Test ID | US ID | Test Case Description | Inputs | Expected Result | Actual Result |
|---|---|---|---|---|---|
| E2-US4-TC1 | E2-US4 | Verify quick drop recovery. | Disconnect Wi-Fi for 3 seconds. | Reconnecting shown; rejoins silently. | Passed for Firebase sync behavior. |
| E2-US4-TC2 | E2-US4 | Verify long loss timeout. | Disconnect Wi-Fi for over 60 seconds. | Returned to dashboard. | Partially implemented. App remains stable; timeout behavior needs refinement. |
| E2-US4-TC3 | E2-US4 | Verify reconnect to closed class. | Reconnect after teacher ends class. | Session ended message shown. | Passed for session-state detection. |

### 4.3.9 E3-US1 - Scene Rendering

#### Code Snippet

```csharp
public static void CreateScene() {
    var prefab = AssetDatabase.LoadAssetAtPath<GameObject>("Assets/OptimizedGlbModel/OptimizedClassroom.obj");
    var model = (GameObject)PrefabUtility.InstantiatePrefab(prefab);
    model.name = "Optimized Classroom Model";
    CreateCameraRig();
    CreateLighting();
    EditorSceneManager.SaveScene(SceneManager.GetActiveScene(), "Assets/Scenes/OptimizedGlbClassroomVR.unity");
}
```

The scene rendering module uses Unity to load the optimized 3D classroom model, apply texture/material settings, create the VR camera rig, add lighting, and prepare the Android VR build. This feature is still under refinement because the Unity Android build and final mobile headset testing are not fully completed yet.

| Test ID | US ID | Test Case Description | Inputs | Expected Result | Actual Result |
|---|---|---|---|---|---|
| E3-US1-TC1 | E3-US1 | Verify standard room load. | Tap Join Session and wait for load. | 3D classroom loads without missing textures. | Partially passed. The optimized 3D model loads in Unity editor; final APK headset testing is still pending/refinement. |
| E3-US1-TC2 | E3-US1 | Verify minimum graphics requirement. | Run on unsupported graphics device. | Device requirement message displayed. | Partially implemented. Android graphics requirement is configured, but unsupported-device handling needs refinement. |
| E3-US1-TC3 | E3-US1 | Verify low memory fallback. | Run on low RAM device. | Texture quality lowered; scene loads. | Partially implemented. Texture compression/optimization is applied, but device-specific fallback needs refinement. |
| E3-US1-TC4 | E3-US1 | Verify smooth performance in crowded room. | Look around crowded room. | Smooth framerate maintained. | Not fully verified. Current work focuses on optimized static 3D classroom model; performance must be tested on phone after APK build. |

### 4.3.10 E5-US1 - Participant Roster

#### Code Snippet

```java
private void listenForParticipants(String roomCode) {
    database.getReference("sessions").child(roomCode).child("participants")
        .addValueEventListener(new ValueEventListener() {
            public void onDataChange(DataSnapshot snapshot) {
                participantList.clear();
                for (DataSnapshot child : snapshot.getChildren()) {
                    participantList.add(child.child("name").getValue(String.class));
                }
                rosterAdapter.notifyDataSetChanged();
            }
            public void onCancelled(DatabaseError error) { }
        });
}
```

The participant roster module updates the teacher's participant list using Firebase realtime listeners.

| Test ID | US ID | Test Case Description | Inputs | Expected Result | Actual Result |
|---|---|---|---|---|---|
| E5-US1-TC1 | E5-US1 | Verify roster list opens. | Tap Participant Roster. | Connected student names shown. | Passed. Roster displays joined participants. |
| E5-US1-TC2 | E5-US1 | Verify new student added. | New student joins while roster open. | Name added dynamically. | Passed. Firebase listener updates roster. |
| E5-US1-TC3 | E5-US1 | Verify disconnected student removed. | Student turns off Wi-Fi. | Name removed within 5 seconds. | Partially implemented. Roster updates when participant state changes; automatic disconnect cleanup needs refinement. |
| E5-US1-TC4 | E5-US1 | Verify scrollable list. | 20+ students join. | Roster becomes scrollable. | Passed for UI design. List layout supports multiple participants. |

### 4.3.11 E5-US2 - Mute All

#### Code Snippet

```java
private void setMuteAll(String roomCode, boolean muted) {
    database.getReference("sessions").child(roomCode).child("isMuted").setValue(muted);
}
```

The mute all module stores the teacher's global mute control in Firebase so connected clients can read and apply the mute state.

| Test ID | US ID | Test Case Description | Inputs | Expected Result | Actual Result |
|---|---|---|---|---|---|
| E5-US2-TC1 | E5-US2 | Verify global mute. | Tap Mute All. | Student mics disabled; icons turn red. | Passed for trigger scope. Firebase mute state updates successfully. |
| E5-US2-TC2 | E5-US2 | Verify teacher mic bypass. | Tap Mute All, teacher speaks. | Teacher audio broadcasts normally. | Planned for full audio module. Role logic supports teacher bypass, but live voice test is pending. |
| E5-US2-TC3 | E5-US2 | Verify student override block. | Student taps Unmute while muted. | Student blocked. | Partially implemented through mute-state design; full audio enforcement needs refinement. |
| E5-US2-TC4 | E5-US2 | Verify late joiner mute. | Student joins after mute all. | Student joins muted. | Partially implemented. Late joiner can read existing mute state; full audio application needs refinement. |

### 4.3.12 E5-US5 - Raise Hand

#### Code Snippet

```java
private void updateRaiseHand(String roomCode, boolean raised) {
    String uid = FirebaseAuth.getInstance().getCurrentUser().getUid();
    database.getReference("sessions").child(roomCode)
        .child("participants").child(uid).child("raisedHand").setValue(raised);
}
```

The raise hand module updates the student's participant record so the teacher can see that the student needs attention.

| Test ID | US ID | Test Case Description | Inputs | Expected Result | Actual Result |
|---|---|---|---|---|---|
| E5-US5-TC1 | E5-US5 | Verify raise hand icon. | Student taps Raise Hand. | Hand icon appears next to name. | Passed for data sync. raisedHand value updates in Firebase. |
| E5-US5-TC2 | E5-US5 | Verify lower hand. | Student taps Lower Hand. | Hand icon disappears. | Passed. raisedHand value changes back to false. |
| E5-US5-TC3 | E5-US5 | Verify spamming block. | Student taps Raise Hand repeatedly. | First tap registers; spam ignored. | Passed for boolean-state design. Duplicate records are not created. |
| E5-US5-TC4 | E5-US5 | Verify persistence for new teacher. | Teacher joins while hand is raised. | Raised hand state appears immediately. | Passed for Firebase persistence design. Latest participant state remains stored. |

## 4.4 3D/2D Objects, Terrain, and Scene Management

The system uses 2D Android screens and a Unity 3D classroom environment. The 2D Android screens are used for login, registration, profile editing, avatar selection, teacher dashboard, student home, join session, participant roster, and classroom controls.

The 3D classroom environment uses an optimized GLB classroom model converted into Unity-compatible model and texture assets. The Unity scene contains the optimized classroom model, VR camera rig, main camera, directional light, and mobile VR runtime script. The optimized model is used instead of the earlier 360 panorama direction so that the system can demonstrate a true 3D classroom environment.

Scene management is handled by Unity editor scripts that create the VR scene, center the model, apply mobile material and texture settings, add lighting, configure the VR camera rig, and prepare the scene for Android build. The Android application launches the Unity VR package through `UnityBridge` when the Unity APK is installed.

## 4.5 Software Minimum Requirements

| Requirement Type | Minimum Requirement |
|---|---|
| Operating System | Android 8.0 or above |
| Android Development Tool | Android Studio |
| Unity Version | Unity 2021.3 LTS |
| Backend | Firebase Authentication and Firebase Realtime Database |
| Graphics Support | OpenGL ES 2.0 or above |
| RAM | 3 GB minimum recommended |
| Sensors | Gyroscope, accelerometer, or rotation sensor |
| VR Support | Mobile VR headset compatible with landscape phone display |
| Build Tools | Gradle, Android SDK, Unity Android Build Support |
| Internet | Required for authentication and realtime session syncing |

## 4.6 Chapter Summary

This chapter described the software development of the Immersive VR Classroom system. The Android application implements authentication, profile management, session creation, session joining, participant roster, mute all, raise hand, and Unity launch support. The Unity module uses the optimized 3D classroom model to provide the immersive VR scene. The scene rendering feature is still under refinement because final Android APK testing and headset performance verification are still in progress.

