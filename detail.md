# Immersive VR Classroom — Project Master Detail & Execution Guide

> **MANDATORY INSTRUCTION FOR ALL AI AGENTS & SESSIONS:**
> 1. **EVERY NEW CHAT OR PROMPT**: Always read and review this `detail.md` file before starting any investigation or implementation.
> 2. **EVERY PROMPT EXECUTION**: Update this `detail.md` file to reflect any code changes, architectural decisions, completed tasks, or status changes.
> 3. **EVERY PROMPT COMPLETION**: Commit and push all work to GitHub (`git add .`, `git commit -m "..."`, `git push origin <active-branch>`) on every prompt turn.

---

## 1. Project Overview & Objectives

**Project Title**: Immersive VR Environment (Virtual Classroom)  
**Repository**: `https://github.com/ayeshaababar18/ImmersiveVREnvironment.git`  
**Active Development Branch**: `feature/vr-classroom-updates`  
**Core Purpose**: A hybrid educational platform enabling teachers to host interactive classes from a 2D web/Android console, while students participate either via a standard 2D view or within an immersive, stereoscopic WebVR classroom using mobile VR headsets (Google Cardboard / phone VR viewers) or WebXR-compatible hardware.

---

## 2. System Architecture & Components

```
+-----------------------------------------------------------------------------------+
|                                 FIREBASE BACKEND                                  |
|   +---------------------+   +-----------------------+   +---------------------+   |
|   | Firebase Auth       |   | Realtime Database     |   | Storage             |   |
|   | (Teacher & Student) |   | (Classes, Sessions,   |   | (Pano 360, Assets)  |   |
|   |                     |   |  Roster, Whiteboard)  |   |                     |   |
|   +---------------------+   +-----------------------+   +---------------------+   |
+------------------------------------------^----------------------------------------+
                                           |
         +---------------------------------+---------------------------------+
         |                                                                   |
+--------v-----------------------------------+             +-----------------v------------------+
|      TEACHER CONSOLE / DASHBOARD           |             |       STUDENT VR CLIENT            |
| - Android App: TeacherDashboardActivity    |             | - Android App: StudentSessionAct.  |
| - Web: Teacher-Web-Dashboard (HTML5/JS)    |             | - WebViewAssetLoader: WebVR        |
| - Features:                                |             | - A-Frame (v1.4.x / Three.js)      |
|   * Screen Sharing capture (WebRTC)        |  WebRTC     | - WebXR Polyfill (Cardboard Gyro)  |
|   * Interactive Whiteboard Canvas          |===========> | - Projection Boards:               |
|     (with 2D Fullscreen expansion)         | (meet.jit.si|   * Left: Realtime Whiteboard      |
|   * Student Roster & Moderation            |  / Jitsi)   |   * Right: Screen Share Stream     |
|     (Mute all, Kick, Hand raises)          |             | - Stereo 360 Classroom Sky Dome   |
|   * Session & Class Lifecycle              |             | - 2D Screen Fullscreen Overlay     |
+--------------------------------------------+             +------------------------------------+
```

### A. Teacher-Student Android Application (`/Teacher-Student-Android-App`)
- **Technology Stack**: Native Android (Java), AndroidX, Material Components, Firebase Android SDK (Auth, Realtime Database), WebKit (`WebViewAssetLoader`), WebRTC.
- **Key Modules & Activities**:
  - `LoginActivity.java` & `RegisterActivity.java`: Role-based authentication (Teacher / Student) with email validation.
  - `TeacherDashboardActivity.java`: Persistent class management, enrollment roster, session initiation, schedule publication, announcements.
  - `StudentHomeActivity.java`: Shows enrolled classes, teacher details, schedule, session entry with room code validation.
  - `TeacherSessionActivity.java`: Embedded WebView hosting `teacher_dashboard.html`, handles screen capture permissions and audio communication.
  - `StudentSessionActivity.java`: Embedded WebView hosting `vr_classroom.html`, configures full-screen immersive sticky mode, audio communication routing (`AudioManager.MODE_IN_COMMUNICATION`), and forwards hardware/Bluetooth controller inputs into the VR scene.
  - `MobileWhiteboardActivity.java` & `DrawingView.java`: Native touch whiteboard drawing tool.
  - `AttendanceReportActivity.java`: Session attendance logs and history.
  - `VrScaniverseActivity.java`: Native OpenGL ES 2.0 360 panorama viewer.

### B. WebVR Immersive Classroom (`/Teacher-Student-Android-App/app/src/main/assets/vr_classroom.html`)
- **Frameworks**: A-Frame, Three.js, WebXR Polyfill (`webxr-polyfill.min.js`), Jitsi Meet External API (`meet.jit.si`).
- **Core Visual & Interactive Elements**:
  - **360° Stereoscopic Environment**: High-resolution equirectangular background (`360view.jpg` / `PXL_20261012_075532543.PANO.jpg`) mapped as a sky cylinder/sphere for realistic classroom presence.
  - **Dual Presentation Wall (Front Wall)**:
    - **Left Board (Whiteboard)**: Synchronized drawing plane updating live from Firebase Realtime Database path `whiteboards/{roomCode}` or direct data stream. Directly clickable in VR to expand.
    - **Right Board (Screen Share)**: Video texture plane subscribing to teacher's WebRTC desktop screen stream (`meet.jit.si`). Directly clickable in VR to expand.
  - **Camera Rig & Controls**:
    - Dual stereoscopic rendering in VR mode.
    - Gyroscope head tracking via WebXR Polyfill.
    - Interactive Gaze Cursor (`<a-cursor>`) with reticle.
    - Laser Pointer VR Controller entities for WebXR motion controllers and Bluetooth gamepads.
  - **Classroom Controls Bar**:
    - Fixed at eye/chest level (`position="0 0.82 -2.3" rotation="-16 0 0"`) to prevent lens distortion and double vision.
    - Non-wrapping headers and subheadings.
    - 6 neatly proportioned buttons: Screen Focus [X], Board Focus [Y], Mic [L1], Hand [B], Recenter [Start], Leave.
  - **2D Screen Fullscreen Focus Overlay**:
    - Floating tabs for Teacher's Screen and Class Whiteboard.
    - High-performance, zero-latency 2D canvas and video rendering with easy exit button.

### C. Teacher Web Dashboard (`/Teacher-Web-Dashboard` & `teacher_dashboard.html`)
- Standalone HTML5/JS dashboard (`index.html`, `dashboard.html`).
- **Role-Based Access Control**: Strict educator role verification on both login (`handleTeacherLogin`) and session restoration (`auth.onAuthStateChanged`) querying Firebase Realtime Database (`/users/{uid}/role`). Automatically denies entry and signs out student or unauthorized accounts with a prominent "Access Denied" overlay.
- **Whiteboard Engine**: High-performance canvas drawing with pen, highlighter, eraser, shapes, color pickers, and undo/clear commands that broadcast stroke events to Firebase. Includes 2D Fullscreen toggle (`⛶ Fullscreen`).
- **Screen Sharing**: Broadcasts via `navigator.mediaDevices.getDisplayMedia` into the shared Jitsi Meet room. Forced MCU routing (`p2p: { enabled: false }`) guarantees delivery to students.
- **Moderation Panel**: Realtime participant list, individual mute, mute all, kick student, hand raise indicator counter.

### D. Unity VR Project (`/VR-Classroom-Unity-App` & `/ScaniversePhoneVR`)
- Historical / alternative implementation: Unity IL2CPP ARM64 VR classroom.
- Uses Photon Fusion for multiplayer player movement, Agora RTC for spatial voice audio, and Cardboard SDK.

---

## 3. Firebase Realtime Database Schema

```json
{
  "users": {
    "$uid": {
      "name": "Full Name",
      "email": "user@example.com",
      "role": "teacher | student",
      "avatarId": 1
    }
  },
  "classes": {
    "$classId": {
      "teacherId": "$uid",
      "subject": "Mathematics",
      "section": "CS-A",
      "status": "idle | live",
      "activeSessionCode": "123456",
      "announcement": "Exam tomorrow",
      "schedule": "Mon 10:00 AM"
    }
  },
  "enrollments": {
    "$classId": {
      "$studentUid": true
    }
  },
  "sessions": {
    "$roomCode": {
      "classId": "$classId",
      "teacherId": "$teacherUid",
      "status": "open | closed",
      "createdAt": 1730355000000,
      "participants": {
        "$participantUid": {
          "name": "Student Name",
          "isMuted": false,
          "handRaised": false,
          "joinedAt": 1730355050000
        }
      },
      "whiteboard": {
        "strokes": "..."
      }
    }
  }
}
```

---

## 4. Recent Development Progress & Commit Log

| Commit / Change | Summary | Key Files Modified |
|---|---|---|
| `Current` | Implement real-time Class Chat (`classChats/{classId}`), in-class live side chat + toasts (Student VR & Teacher Live Studio), Share Class Code / Invitation Link (`join.html`, Android deep-link & login redirect, duplicate-safe self-enrollment), background student notifications (`ClassroomNotificationService` for announcements, live class starts, enrollments), and fix Previous Class Bulletins rendering (`item.val` bug); deploy RTDB rules & Web Hosting | `ClassChatActivity.java`, `ClassroomNotificationHelper.java`, `ClassroomNotificationService.java`, `activity_class_chat.xml`, `item_chat_message.xml`, `TeacherDashboardActivity.java`, `StudentHomeActivity.java`, `StudentSessionActivity.java`, `LoginActivity.java`, `AndroidManifest.xml`, `item_teacher_class.xml`, `item_enrolled_class.xml`, `activity_student_home.xml`, `strings.xml`, `database.rules.json`, `vr_classroom.html`, `teacher_dashboard.html`, `Teacher-Web-Dashboard/dashboard.html`, `Teacher-Web-Dashboard/index.html`, `Teacher-Web-Dashboard/join.html`, `detail.md` |
| `Prev` | Clean up unused Tier 1 backups/logs/temp assets (~252 MB freed); fix VR Cardboard raycasting & projected button hitboxes, Bluetooth remote key/trigger mappings, and Back button VR→2D exit; implement 5-min kick cooldown with post-cooldown teacher rejoin Allow/Deny permission flow | `vr_classroom.html`, `student.html`, `StudentSessionActivity.java`, `StudentHomeActivity.java`, `JoinSessionActivity.java`, `TeacherSessionActivity.java`, `teacher_dashboard.html`, `Teacher-Web-Dashboard/dashboard.html`, `Teacher-Web-Dashboard/index.html`, `detail.md` |
| `Prev` | Polished error presentation across Web Dashboard and Android apps: parse Firebase Auth raw JSON/codes into friendly messages, suppress default error signs, add real-time input error clearing, and display clean toasts and alerts | `FirebaseErrorParser.java`, `LoginActivity.java`, `RegisterActivity.java`, `ForgotPasswordActivity.java`, `ProfileEditActivity.java`, `StudentHomeActivity.java`, `JoinSessionActivity.java`, `strings.xml`, `styles_neon.xml`, `dashboard.html`, `index.html`, `teacher_dashboard.html`, `classroom.html` |
| `53c475f` | Strict teacher role restriction on Web Dashboard login and session restore: non-teacher/student accounts are blocked with prominent "Access Denied" and immediately signed out | `dashboard.html`, `index.html`, `teacher_dashboard.html` |
| `619da83` | Fix teacher mobile session WebView sidebar drawer and separate enrolled classes into Teams/Zoom style section in student app | `item_enrolled_class.xml`, `item_teacher_class.xml`, `StudentHomeActivity.java`, `TeacherDashboardActivity.java`, `index.html`, `dashboard.html`, `teacher_dashboard.html`, `bg_announcement_box.xml`, `bg_schedule_box.xml` |
| `26da0f9` | Strict email validation, trusted provider restrictions (@gmail, @outlook, @hotmail, @yahoo, @icloud, .edu), mandatory email verification link confirmation before dashboard access | `EmailValidator.java`, `RegisterActivity.java`, `LoginActivity.java`, `AuthManager.cs`, `index.html`, `dashboard.html`, `teacher_dashboard.html`, `classroom.html`, `strings.xml` |
| `1fb2317` | Enforce strict email regex validation across registration, login, and enrollment for both teachers and students | `EmailValidator.java`, `RegisterActivity.java`, `LoginActivity.java`, `TeacherDashboardActivity.java`, `AuthManager.cs` |
| `9d4ba40` | Sync class announcements cross-platform and enhance card UI with dedicated announcement & schedule blocks | `TeacherDashboardActivity.java`, `StudentHomeActivity.java`, `teacher_dashboard.html`, `dashboard.html`, `index.html`, `item_enrolled_class.xml`, `item_teacher_class.xml` |
| `26da0f9` | Enforce trusted domain whitelist (Gmail, Outlook, Hotmail, Yahoo, iCloud, .edu) and mandatory email verification link across all apps | `EmailValidator.java`, `RegisterActivity.java`, `LoginActivity.java`, `AuthManager.cs`, `dashboard.html`, `index.html`, `teacher_dashboard.html`, `classroom.html`, `EmailValidatorTest.java` |
| `1fb2317` | Add strict email validation regex across Android, Web, and Unity | `RegisterActivity.java`, `LoginActivity.java`, `TeacherDashboardActivity.java`, `AuthManager.cs`, `index.html`, `dashboard.html`, `teacher_dashboard.html` |
| `2229ab8` | Resolve student presence disconnect lifecycle (heartbeat, onDisconnect, 45s threshold) and update control icons to 24px outline SVGs with distinct active/off states | `StudentSessionActivity.java`, `JoinSessionActivity.java`, `StudentHomeActivity.java`, `dashboard.html`, `index.html`, `vr_classroom.html`, `teacher_dashboard.html` |
| `1e5a722` | Fix teacher screen sharing display, realign VR HUD console, enable full VR controller/gaze interaction, and add 2D expansion options | `vr_classroom.html`, `StudentSessionActivity.java`, `teacher_dashboard.html`, `Teacher-Web-Dashboard/dashboard.html`, `Teacher-Web-Dashboard/index.html` |
| `1e5a722` | Fix teacher screen sharing display, realign VR HUD console, enable full VR controller/gaze interaction, and add 2D expansion options | `vr_classroom.html`, `StudentSessionActivity.java`, `teacher_dashboard.html`, `Teacher-Web-Dashboard/dashboard.html`, `Teacher-Web-Dashboard/index.html` |
| `7ff1c26` | Docs: create detail.md and establish continuous workflow tracking | `detail.md` |
| `2ccb75e` | Fix screen sharing and whiteboard synchronization in VR classroom and dashboards | `vr_classroom.html`, `teacher_dashboard.html`, `dashboard.html` |
| `bef8dc9` | Add sky background for full 360° stereoscopic view | `vr_classroom.html` |
| `0b67ed9` | Fix: align VR boards to front wall, fix panel clipping, add controller input | `vr_classroom.html`, `StudentSessionActivity.java` |
| `ca53f69` | Fix: switch Jitsi domain to `meet.jit.si` and fix screen share track detection | `vr_classroom.html`, `teacher_dashboard.html` |
| `08c97e8` | Fix: perfect board dimension sizing and enable interactive VR controller & gaze clicking | `vr_classroom.html` |
| `cc45b6b` | Feat: real classroom panorama cylinder with front wall board placement | `vr_classroom.html` |

---

## 5. Ongoing Tasks, Current Priorities & Roadmap

- [x] Integrate stereoscopic WebVR classroom with WebXR polyfill.
- [x] Configure Jitsi Meet on `meet.jit.si` for low-latency screen sharing and audio (with `anonymousdomain`, `focus`, and `p2p: false`).
- [x] Establish bidirectional Firebase sync for the whiteboard between teacher canvas and VR board.
- [x] Synchronize teacher dashboard and Android assets (`teacher_dashboard.html` <-> `Teacher-Web-Dashboard/dashboard.html`).
- [x] Implement focus-zoom mode: allow students in VR to gaze/click a button or board to bring either the whiteboard or screen share into full-view focus.
- [x] Implement 2D screen expansion: buttons on 2D HUD and tab switcher inside `#fs-focus-overlay` to view screen share and whiteboard in native 2D fullscreen.
- [x] Realign VR HUD console to eliminate Cardboard lens clipping and text collisions.
- [x] Fix Bluetooth controller and gaze reticle clicking for all standard gamepads and clickers.
- [x] Enable direct screen-touch raycasting: tapping on VR buttons/boards with finger on phone screen activates them via Three.js raycasting (stereo-aware NDC per-eye normalization), bypassing the need for a physical Bluetooth controller.
- [x] Robust `executeVRClickOnElement`: walks parent hierarchy, derives action from element ID, and directly calls `toggleFocus`, `toggleMute`, `toggleHand`, `fixScreen`, `endClass`, `exitFocusView` instead of relying on `emit('click')` alone.
- [x] Fix `syncFocusTexture` to set `material.map.needsUpdate = true` so expanded focus view textures refresh every frame.
- [x] Resolve student presence disconnect lifecycle and replace control icons with 24px SVGs.
- [x] Enforce strict email validation and trusted provider restrictions (Gmail, Outlook, Hotmail, Yahoo, iCloud, .edu).
- [x] Enforce email verification link confirmation before granting dashboard/session access.
- [x] Fix cross-platform class announcement sync between Web Dashboard and Android Student/Teacher apps.
- [x] Create prominent dedicated Announcement and Schedule areas in Student & Teacher class cards with LMS styling.
- [x] Implement collapsible mobile sidebar drawer with hamburger toggle for teacher session WebView so live session content is not blocked.
- [x] Separate enrolled classes into dedicated section in Student App (Teams/Zoom style) with top segment controls and bottom navigation tabs.
- [x] Enforce strict teacher role verification on Web Dashboard login and session restore (blocks student accounts from logging into Teacher Portal).
- [x] Polish error presentation across Web Dashboard and Android apps (eliminate raw JSON/codes, remove default error signs, show clean user-facing toasts and alerts with live dismissal on typing).
- [x] Fix Cardboard stereoscopic VR direct-touch raycasting (WebXR ArrayCamera + barrel distortion compensation + projected button hitboxes), Bluetooth remote mappings, and VR→2D Back button handling.
- [x] Implement 5-minute kick cooldown and post-cooldown teacher rejoin permission request (Allow/Deny) across Student App, Teacher Android Session, and Teacher Web Dashboard.
- [x] Add network status and reconnect indicators inside the VR HUD.
- [ ] Validate audio speakerphone routing and microphone permission handling across Android 12, 13, and 14+ on physical devices (`SessionAudioHelper` implemented for API 31+ `setCommunicationDevice` & permission filtering).
- [ ] Finalize end-to-end integration tests between teacher web console and mobile student headset.

---

## 6. Continuous Workflow Protocol for AI Prompts

Whenever an AI assistant receives a prompt in this workspace:
1. **Pre-execution Review**: Inspect `detail.md` to load the current system state, architecture, and backlog.
2. **Implementation**: Make minimal, robust, and well-tested changes following established project patterns.
3. **Documentation Update**: Update `detail.md` with:
   - Newly added or modified features.
   - Any bug fixes and root-cause notes.
   - Updated checklist items in the roadmap.
4. **Git Push**: Execute:
   ```bash
   git add .
   git commit -m "<concise descriptive message>"
   git push origin feature/vr-classroom-updates
   ```
   Confirm that the push succeeds.


## 7. Single Active Live Class Enforcement
- Prevented teachers from starting or running multiple live classes/sessions simultaneously across Web (`Teacher-Web-Dashboard/dashboard.html`, `Teacher-Web-Dashboard/index.html`), Android Teacher WebView (`Teacher-Student-Android-App/app/src/main/assets/teacher_dashboard.html`), and Native Android (`TeacherDashboardActivity.java`, `SessionLiveness.java`).
- Added Firebase + `SessionLiveness` pre-start checks (`startClassLive` / `quickStartSession` / `rejoinLiveSession` in HTML; `ensureNoLiveSessionBeforeStart` / `checkLiveClassCandidates` / `checkStandaloneSavedSession` in Java) so genuine active sessions block starting a second class (prompting to open or end the existing live class), while abandoned/stale sessions are automatically closed first.
- Added unit tests in `SessionLivenessTest.java` covering `isLiveClassStatus` and `isOwnedByTeacher`.


## 8. Report Test-Case UI Text & Gaze Timer Alignment
- Adjusted VR gaze fuse duration in `vr_classroom.html` from `2000ms` to `1200ms` (`1.2s`) to match E3-US7 test cases (`TC66` / `TC67`).
- Aligned Android `strings.xml`, `TeacherDashboardActivity.java`, `teacher_dashboard.html`, and `Teacher-Web-Dashboard` (`dashboard.html`, `index.html`) toast/empty-state texts with report test expectations (`error_invalid_email`, `error_class_access_denied`, `session_status_closed`, `error_already_enrolled`, email-lookup `"No student found with this email"`, and `"Waiting for students to join..."`), without altering core security checks or major functionality.


## 9. VR HUD Network Indicator & Android 12–14+ Communication Audio Helper
- Added `#vr-net-status` inside `#vr-hud-console` in `vr_classroom.html` synchronized with `setStatus(s)`, `initVRNetworkMonitor()` (`online`/`offline` + Firebase `.info/connected`), and Jitsi `CONNECTION_DISCONNECTED` so connection/reconnecting status is visible in stereoscopic Cardboard VR mode.
- Extracted `SessionAudioHelper.java` for `StudentSessionActivity` and `TeacherSessionActivity`: uses `AudioManager.setCommunicationDevice(...)` on Android 12+ (API 31+) preferring wired/USB/Bluetooth headsets over built-in speakerphone, restores `clearCommunicationDevice()`/`MODE_NORMAL` on destroy, removes the duplicate `requestPermissions` loop inside `StudentSessionActivity.setupWebView()`, and filters WebView `PermissionRequest` resources against OS-level `RECORD_AUDIO`/`CAMERA` grants.
- Added `SessionAudioHelperTest.java` unit tests covering device preference ordering and WebView permission filtering.


## 10. Teacher Unmute All Sync, 2D/VR HUD Visibility & Student Leave Confirmation
- **Teacher Unmute All / Unmute Student Sync**: Fixed `setTeacherMuteLock(locked)` and `initLocalAudio(unmuteAfter)` in `vr_classroom.html` and `student.html` (outside `// <vr-class-fixes:mic-lock>` to preserve parity) so lifting a teacher lock (`wasLocked === true -> false`) unmutes the student's Jitsi audio track, syncs `AndroidBridge.setMuteState(false)`, updates the mic button UI, and displays `"Teacher unmuted your microphone"` instead of keeping the microphone muted; updated `StudentSessionActivity.attachParticipantListener()` to clear `isMuted` and toast on unlock, and synced `isMutedAllLive` from `sessions/{roomCode}/isMuted` in `teacher_dashboard.html`.
- **Hide 3D VR Controls in 2D View**: Set `<a-entity id="vr-hud-console" visible="false" ...>` in `vr_classroom.html` and added `syncVRHudConsoleVisibility()` (called from `syncVRPresence()`, `enterFocusMode()`, `exitFocusView()`, and `DOMContentLoaded`) plus `isEntityVisible` guards in `vr-btn-click` and `gaze-progress` so the 3D controller console is hidden on the flat 2D screen while continuing to display and respond in stereoscopic Cardboard VR mode.
- **Student Leave Session Confirmation**: Added `confirmLeaveSession()` (`AlertDialog` with `leave_class_confirm_title` / `leave_class_confirm_message`) and `WebAppInterface.requestEndClass()` in `StudentSessionActivity.java`, wired `onBackPressed()` (in 2D mode) and `vr_classroom.html` `endClass()` to ask confirmation before calling `handleVRExplicitLeave()`, `markStudentLeft()`, and `finish()`, and moved `handleWebExplicitLeave()` inside `confirm(...)` in `student.html`.


## 11. Multi-Student Voice Communication Fix
- **Root Cause**: `vr_classroom.html` (`handleRemoteTrack`) attached every remote Jitsi audio track to a single shared `<audio id="teacher-audio">` element, so each incoming participant audio track replaced the previous participant's `srcObject`—allowing students to hear only one remote speaker (typically the teacher) rather than each other.
- **Fix**: Updated `vr_classroom.html` (`attachRemoteAudioTrack`, `detachRemoteAudioTrack`, `clearParticipantAudio`, `clearAllRemoteAudio`) and `Teacher-Web-Dashboard/student.html` to create and manage a dedicated `<audio>` element per remote participant/track (`remoteAudioEls` / `remoteAudioElsWeb`) and clean up audio elements on `TRACK_REMOVED`, `USER_LEFT`, and reconnects so students can hear both the teacher and other unmuted classmates simultaneously.
