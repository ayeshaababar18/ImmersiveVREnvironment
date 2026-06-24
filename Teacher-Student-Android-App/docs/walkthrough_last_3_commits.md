# Walkthrough: Last 3 Git Commits

This document provides a comprehensive walkthrough of the features, refactoring, and UI improvements introduced in the last three commits of the **Immersive VR Environment (VR Classroom)** Android Application.

---

## Summary of Commits

| Commit SHA | Type / Title | Key Achievements |
| :--- | :--- | :--- |
| **`b690cef`** | `feat: add full name support...` | Integrated full name into user registration, updated profile editing with dropdowns for department/avatar, redesigned the student home screen to feature direct room verification and launch, and refreshed all activity layouts. |
| **`3a3d529`** | `feat: redesign student dashboard...` | Updated Android Studio compiler configurations, deployment targets, AVD device management profiles, and renamed the IDE project name to `VRClassroom`. |
| **`a19b501`** | `feat: implement Join Session...` | Implemented Room Code verification, participant rosters, a lightweight foreground connection manager with exponential backoff, and the launch contract for the Unity VR app. |

---

## Detailed Commit Walkthrough

### 1. Commit `a19b501` — Join Session & Connection Management

This commit focused on establishing the communication layer between the teacher dashboard, the student client, and the external Unity VR application.

#### Core Architectural Changes
* **Connection Manager (`ConnectionManager.java`):**
  Introduced a singleton class to monitor network connectivity using a handler-based exponential backoff loop. When connection drops are detected, it schedules lightweight retries (doubling delay up to a maximum of 30 seconds) to notify active foreground activities.
* **Join Session Flow (`JoinSessionActivity.java`):**
  Added an activity that allows students to input a 6-digit room code, registers their details under `/sessions/{roomCode}/participants/{uid}` in the Firebase Realtime Database, and registers a listener to update the client if the teacher mutes the room (`isMuted`).
* **Unity Integration Contract (`UnityBridge.java`):**
  Provides helper functions to check if the Unity package `com.fyp.vrclassroom3d` is installed on the user's device and builds a launch Intent with extras containing `ROOM_CODE` and `USER_ID`.
* **Teacher Dashboard Enhancements:**
  Added a realtime dynamic `LinearLayout` roster displaying all active students, their mute statuses, and raised hand states, listening directly to `/sessions/{roomCode}/participants`.

#### Data Flow & Integration Contract

```mermaid
sequenceDiagram
    participant Teacher
    participant Firebase RTDB
    participant Student (Android)
    participant Unity VR App

    Teacher->>Firebase RTDB: Generate Room (write roomCode, status="waiting", isMuted=false)
    Note over Teacher,Firebase RTDB: /sessions/{roomCode}
    Student (Android)->>Firebase RTDB: Verify roomCode & fetch teacher details
    Firebase RTDB-->>Student (Android): Room details (teacherName)
    Student (Android)->>Firebase RTDB: Add participant info (/participants/{uid})
    Student (Android)->>Unity VR App: Launch via Intent (extras: ROOM_CODE, USER_ID, CONNECTED_TEACHER)
    Unity VR App->>Firebase RTDB: Listen to /sessions/{roomCode}
    Teacher->>Firebase RTDB: Toggle Mute All (write isMuted=true)
    Firebase RTDB-->>Unity VR App: Mute state update
```

> [!NOTE]
> Detailed guidelines regarding Intent attributes and manual testing steps were added in `docs/UNITY_INTEGRATION.md` and `docs/ANDROID_TESTING.md`.

---

### 2. Commit `3a3d529` — Project Configurations & Renaming

This commit configured compilation settings and AVD device mapping profiles for Android Studio:
* Re-named the project to **`VRClassroom`** under IDE metadata.
* Configured compile settings (`compiler.xml`) enforcing Bytecode Target Level **`17`** (Java 17).
* Added target selector caches (`deploymentTargetSelector.xml`), device table managers (`deviceManager.xml`), and disabled redundant JUnit test discovery producers to speed up IDE sync cycles.

---

### 3. Commit `b690cef` — User Profile Upgrade & Unified Student Home Redesign

This commit completely overhauled the user experience and visual layouts across the app, consolidating the student session-joining path.

#### Unified Student Home Screen
Instead of navigating to a standalone `JoinSessionActivity`, the student dashboard (`StudentHomeActivity`) was redesigned to contain the room code entry and verification card directly on the home page:
1. Student enters a 6-digit room code.
2. The app queries the Firebase path `/sessions/{roomCode}` to verify its existence.
3. Once verified, it fetches the connected teacher's identifier, queries `/users/{teacherId}` to fetch their `fullName`, and displays the active teacher's name dynamically.
4. The **Enter VR Classroom** button is enabled, allowing a one-click launch of the Unity app with the proper extras payload.

```
+------------------------------------------+
|  Welcome, [Student Name]                 |
|                                          |
|  +-- Verify Room Code ----------------+  |
|  | Enter 6-digit Code: [ 1 2 3 4 5 6 ] |  |
|  | [ VERIFY ]                          |  |
|  +-------------------------------------+  |
|                                          |
|  Connected Teacher: Prof. Jane Doe       |
|                                          |
|  [ ENTER VR CLASSROOM ] (Enabled)        |
+------------------------------------------+
```

#### Registration & Profile Management Upgrades
* **Full Name Integration:** Added a "Full Name" input field to `RegisterActivity`. On registration, it saves the display name via `UserProfileChangeRequest` (Firebase Auth) and writes the name under `/users/{uid}/fullName` in the database.
* **Dropdown Selection Chips:** Redesigned `ProfileEditActivity` to feature dynamic material autocomplete dropdowns for **Department** and **Avatar Selection** (populated via XML string arrays).
* **Enhanced Profile Fields:** Students and Teachers can now save and update:
  * Full Name (`fullName`)
  * University Registration ID (`universityId`)
  * Department (`department`)
  * Avatar ID (`avatarId`)

> [!TIP]
> The profile display incorporates Material `Chip` components to render the user's registered Email and Account Role in a read-only badge format, minimizing visual clutter.

---

## File Modifications Index

Below is a summary of files added or modified across these commits:

| Category | File Path | Description |
| :--- | :--- | :--- |
| **Logic & Activities** | `ConnectionManager.java` | Handles exponential backoff reconnect monitoring. |
| | `UnityBridge.java` | Builds intents for launching `com.fyp.vrclassroom3d`. |
| | `RegisterActivity.java` | Captures Full Name and sets Firebase Auth display names. |
| | `ProfileEditActivity.java` | Manages registration IDs, departments, and avatars. |
| | `StudentHomeActivity.java` | Unified verification and direct Unity launching. |
| **Layouts & Resources** | `activity_student_home.xml` | Refreshed dashboard, including code verification card. |
| | `activity_profile_edit.xml` | Renders TextInputLayouts and Autocomplete drop-downs. |
| | `activity_register.xml` | Added Full Name fields. |
| | `strings.xml` / `arrays.xml` | Defines static selectors for Departments/Avatars. |
| **Configurations** | `.idea/compiler.xml` | Forces compilation level to Java 17. |
| | `.idea/misc.xml` | Cleans up IDE workspace and component configurations. |
