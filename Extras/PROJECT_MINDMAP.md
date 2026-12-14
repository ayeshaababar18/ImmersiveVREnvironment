# 🧠 Immersive VR Classroom — Master Architecture & Mind Map

Welcome! This document provides an exhaustive, multi-layered breakdown of the **Immersive VR Classroom** project.

---

## 👁️ How to View This Mind Map in Obsidian

You have **3 distinct ways** to explore this mind map depending on your viewing preference:

### Option 1: Native Obsidian Canvas (Recommended for Visual Exploration)
We generated a native Obsidian Canvas file: [`PROJECT_MINDMAP.canvas`](file:///home/mujtaba/Projects/ImmersiveVREnvironment/PROJECT_MINDMAP.canvas).
1. Open **Obsidian**.
2. If this project folder is your Obsidian Vault (or within your vault), locate `PROJECT_MINDMAP.canvas` in the left file explorer and click it.
3. *Alternatively*, drag and drop `PROJECT_MINDMAP.canvas` directly into Obsidian.
4. **Controls**:
   - **Scroll Wheel**: Zoom in and zoom out smoothly.
   - **Click & Drag empty space**: Pan across the architectural modules.
   - **Click nodes**: Highlight connections and read detailed specifications.
   - **Drag nodes**: Re-arrange boxes however you like!

---

### Option 2: Native Mermaid Mind Map (Zero Plugins Needed)
Obsidian renders Mermaid mind maps natively inside note preview:
1. Open [`PROJECT_MINDMAP.md`](file:///home/mujtaba/Projects/ImmersiveVREnvironment/PROJECT_MINDMAP.md) in Obsidian.
2. Switch to **Reading View** (Click the **Book Icon** in the top right, or press `Ctrl + E` / `Cmd + E`).
3. Obsidian will automatically render the interactive graphical diagram below:

```mermaid
mindmap
  root((🎓 Immersive VR<br/>Classroom))
    👨‍🏫 Teacher Ecosystem
      Web Dashboard
        index.html - Class Mgmt & Roster
        classroom.html - Live Lecture Console
        run_dashboard_locally.sh - Python Server
        WebRTC Broadcaster - alpha.jitsi.net
        Interactive Whiteboard Canvas - Vector Stream
        Screen Share Broadcaster - Firebase State
        Global Mute & Student Moderation
      Android Teacher App
        TeacherDashboardActivity.java - Room Gen
        TeacherSessionActivity.java - Class Hub
        MobileWhiteboardActivity.java - Touch Canvas
        AttendanceReportActivity.java - Audit Logs
    🧑‍🎓 Student Ecosystem
      Android Native Portal
        LoginActivity.java & RegisterActivity.java
        StudentHomeActivity.java - Class Cards
        JoinSessionActivity.java - 6-Digit Code Check
        StudentSessionActivity.java - WebView Host
        Native Sensor Lock - sensorLandscape
        Sticky Immersive Fullscreen - enterImmersiveMode
        Screen Sleep Lock - FLAG_KEEP_SCREEN_ON
      3D VR Environment
        vr_classroom.html - A-Frame & Three.js Engine
        student.html - Web Fallback Version
        Scaniverse.glb - 3D Photogrammetry Auditorium
        Dedicated Screen Board - Presentation Plane
        Synchronized Whiteboard - 3D Mesh
        In-VR Gaze Console - Gaze & Remote Controls
    🥽 Stereoscopic VR Engine
      WebXR Polyfill Layer
        webxr-polyfill.min.js - Local Asset
        CardboardVRDisplay - Barrel Distortion
        Device Parameters DB - Lens Calibration
      Dual-Camera Stereo Fallback
        THREE.StereoCamera - Aspect 0.5
        Scissor Viewport Split - [0..w/2] & [w/2..w]
        64mm IPD - Interpupillary Depth
        Guaranteed 3D on Any Phone or WebView
      Physical Alignment
        vr-center-divider - Lens Center Notch
        fixScreen - Stage Yaw Auto-Alignment
        No System Bars - Zero Asymmetric Offsets
      Input System
        Head Gyroscope - DeviceOrientation
        Non-fusing Gaze Reticle - vr-cursor
        Bluetooth VR Gamepad - Enter/Space/BtnA
        Canvas Button Textures - Red/Green/Amber
    📡 Real-Time WebRTC Media
      alpha.jitsi.net Cloud Server
        Unlimited Duration - Zero 5-min Limit
        Free Open Access - No Auth Paywall
        Dual Transport - WebSocket + BOSH Fallback
      Media Pipelines
        Teacher Mic - Ambient Audio Element
        Student Mic - WebRTC Audio Return Track
        Desktop Screen Share - Video Track Capture
      3D Texture Projection
        THREE.VideoTexture - Hardware Binding
        NeedsUpdate Loop - 30 FPS Refresh
        screen-board Mesh Material Mapping
    🔥 Firebase Cloud Backend
      Authentication
        Email and Password Onboarding
        Role-based Access - Teacher vs Student
      Realtime Database
        users/uid - Profiles, Roles, Avatars
        classes/classId - Subjects, Rosters
        enrollments/studentUid - Roster Security
        sessions/roomCode - Live Lecture State
          status - active / closed
          isMuted - Global Teacher Mute
          screenShare - State & Timestamps
          whiteboard/strokes - Vector Points
          participants/uid - Real-time Presence
          participantHistory/uid - Audit Trail
        attendance/roomCode - Permanent History
      Security Rules
        database.rules.json
        Teacher-owned Classes & Sessions
        Student Self-write Scopes
```

---

### Option 3: Obsidian Mind Map / Markmind Community Plugin
If you have the **Obsidian Mind Map** (by James Lynch) or **Markmind** plugin installed:
1. Open [`PROJECT_MINDMAP.md`](file:///home/mujtaba/Projects/ImmersiveVREnvironment/PROJECT_MINDMAP.md).
2. Press `Ctrl + P` (or `Cmd + P`) to open the Command Palette.
3. Search for: **"Mind Map: Preview the current note"** and hit Enter.
4. The plugin will parse the hierarchical outline below into a collapsible, zoomable tree!

---

## 🌳 Ultra-Detailed Hierarchical Mind Map Outline

### 1. 🎓 Core Project Architecture & Vision
- **Platform Concept**: Hybrid educational platform allowing teachers to teach conveniently from a 2D web/mobile dashboard, while students participate inside an immersive, photorealistic 3D VR lecture hall using affordable mobile Cardboard headsets.
- **Hardware Target**: Commodity Android smartphones, Google Cardboard / VR Box headsets, and 1-hand Bluetooth gamepads.
- **Three Core Pillars**:
  - **Zero-Cost Scalable WebRTC**: `alpha.jitsi.net` (Unlimited duration, no 5-min timeout, no paywalls).
  - **Sub-50ms State Synchronization**: Firebase Realtime Database for stroke vectors, hand raises, and moderation.
  - **Photorealistic Spatial Presence**: 3D photogrammetry-scanned lecture hall (`Scaniverse.glb`) running on WebGL / Three.js / A-Frame.

---

### 2. 👨‍🏫 Teacher Ecosystem

#### A. Teacher Web Dashboard (`Teacher-Web-Dashboard/`)
- **`index.html` (Management Portal)**:
  - Firebase Authentication (Email/Password login and account registration).
  - Class creation (Subject, Section, Description, Class ID).
  - Student roster management (Enroll students by email, verify roster).
  - Quick-start session generator (Generates 6-digit room code e.g. `121684`).
- **`classroom.html` (Live Lecture Console)**:
  - **Live WebRTC Conference**:
    - Embedded `JitsiMeetExternalAPI` connecting to `alpha.jitsi.net`.
    - Room Name convention: `VRClassroom_<6-digit-code>`.
    - Two-way audio routing with active microphone visualizer.
  - **Real-Time Synchronized Whiteboard**:
    - HTML5 `<canvas id="whiteboard">` with smooth Bezier curve drawing.
    - Tools: Pen, Highlighter, Eraser, Clear, Line width slider, Color palette.
    - Normalized coordinate streaming (`x: 0..1, y: 0..1`) pushed to Firebase node `sessions/<roomCode>/whiteboard/strokes`.
  - **Screen Sharing Subsystem**:
    - `toggleShareScreen`: Captures teacher desktop/window via WebRTC.
    - Broadcasts live status to Firebase: `sessions/<roomCode>/screenShare: { active: true/false, timestamp }`.
  - **Student Moderation**:
    - Live participant grid showing connected students, connection health, and avatar IDs.
    - Hand raise notifications (Audio chime + visual pulsing badge).
    - Mute individual student or global "Mute All" (`sessions/<roomCode>/isMuted: true`).
    - Remove student / Kick from session.
  - **Session Cleanup (`endClass()`)**:
    - Sets session status to `closed`.
    - Cleans up active `screenShare` and `participants` nodes.
    - Archives attendance history into permanent records.
- **`run_dashboard_locally.sh`**:
  - Shell script spinning up a local Python HTTP server on port 8000 for development.

#### B. Teacher Android Native App (`Teacher-Student-Android-App/`)
- **`TeacherDashboardActivity.java`**: Native Android class hub, session scheduler, and room code generator.
- **`TeacherSessionActivity.java`**: Mobile management console during active classes.
- **`MobileWhiteboardActivity.java`**: Touch-optimized native Android canvas utilizing `DrawingView.java`.
- **`AttendanceReportActivity.java`**: Historical session reports, student participation durations, and export tools.

---

### 3. 🧑‍🎓 Student Ecosystem

#### A. Native Android Client (`Teacher-Student-Android-App/`)
- **`LoginActivity.java` & `RegisterActivity.java`**:
  - Secure credential authentication via Firebase Auth.
  - Role verification (Ensures student accounts cannot access teacher console).
- **`StudentHomeActivity.java`**:
  - Displays enrolled courses assigned to the student's email.
  - Shows lecture schedule, active announcements, and live "Class in Progress" badges.
- **`JoinSessionActivity.java`**:
  - 6-digit room code entry keypad.
  - Verifies class enrollment: prevents unregistered students from bypassing class rosters.
  - Creates active participant entry in `sessions/<roomCode>/participants/<uid>`.
  - Creates permanent attendance log entry in `sessions/<roomCode>/participantHistory/<uid>`.
- **`StudentSessionActivity.java` (WebView Host)**:
  - **Orientation Locking**: `android:screenOrientation="sensorLandscape"` locks display for VR headsets.
  - **Activity Lifecycle Protection**: `android:configChanges="keyboardHidden|orientation|screenSize|screenLayout|smallestScreenSize"` ensures tilting or inserting into headset never restarts the activity or drops the call.
  - **`enterImmersiveMode()`**: Sticky fullscreen flags (`SYSTEM_UI_FLAG_IMMERSIVE_STICKY`, hides status and navigation bars).
  - **`FLAG_KEEP_SCREEN_ON`**: Prevents phone from sleeping/locking during lecture.
  - **Hardware Audio Setup**: Routes audio to `AudioManager.MODE_IN_COMMUNICATION` with speakerphone enabled.
  - **`AndroidBridge` Interface**:
    - `setMuteState(boolean)`: Syncs student mic state with Firebase.
    - `raiseHand()`: Toggles student hand-raised state in Firebase.
    - `endClass()`: Gracefully exits session, cleans up presence, and finishes activity.
  - **`WebChromeClient`**: Overrides `onPermissionRequest` (auto-grants mic/camera) and `onShowCustomView` (HTML5 fullscreen/VR permission).

#### B. 3D WebVR Classroom Engine (`assets/vr_classroom.html`)
- Hosted locally via `WebViewAssetLoader` from `https://appassets.androidplatform.net/assets/vr_classroom.html`.
- Loads A-Frame 1.4.2, Three.js r147, and lib-jitsi-meet directly into hardware-accelerated WebGL.
- Automatically handles join-on-load via `updateRoomCode(code)`.

---

### 4. 🥽 Stereoscopic VR & Cardboard Engine

#### A. WebXR Polyfill Integration (`webxr-polyfill.min.js`)
- Loaded **before** `aframe.min.js` to patch `navigator.xr`.
- Instantiates `new WebXRPolyfill({ cardboard: true })`.
- Provides Cardboard device parameter calibration, lens profile emulation, and sensor fusion.

#### B. Dual-Camera Stereoscopic Fallback (`THREE.StereoCamera`)
- **Guaranteed Fallback**: If WebXR session negotiation is restricted by the Android WebView or browser:
  - Instantiates `THREE.StereoCamera` with:
    - `aspect = 0.5` (Each eye gets exactly half the screen width).
    - `eyeSep = 0.064` (Standard 64mm biological Interpupillary Distance).
  - Overrides `scene.render`:
    - **Left Eye**: Viewport `[0, 0, width / 2, height]` with left perspective camera.
    - **Right Eye**: Viewport `[width / 2, 0, width / 2, height]` with right perspective camera.
    - Hardware Scissor Test enabled for clean separation without bleeding.

#### C. Physical Alignment & Ergonomics
- **Center Notch Divider (`#vr-center-divider`)**:
  - Vertical 2px line at `50%` screen width matching physical cardboard viewer divider.
- **Fix Screen Recenter (`fixScreen()`)**:
  - Reads camera yaw degrees from `look-controls`.
  - Rotates `#classroom-stage` container to match student gaze yaw.
  - Centers the blackboard directly in front of student with zero physical neck strain.

#### D. In-VR Interaction & Bluetooth Controllers
- **Floating 3D Console (`#vr-hud-console` at `[0, 1.05, -2.4]`)**:
  - 🎤 **Mic Button**: Red (`#ef4444`) when muted, green (`#22c55e`) when speaking.
  - ✋ **Raise Hand Button**: Amber (`#f59e0b`) when raised, notifies teacher in real-time.
  - 🎯 **Fix Screen Button**: Sky blue (`#0284c7`), triggers stage re-centering.
  - 🚪 **Leave Button**: Dark red (`#dc2626`), safely exits room.
- **Dynamic 2D Canvas Textures**:
  - Off-screen `<canvas>` elements (`cvs-btn-mic`, `cvs-btn-hand`, etc.) rendered via `THREE.CanvasTexture` for crisp vector text in 3D.
- **Input Raycasting**:
  - Circular gaze cursor (`#vr-cursor`) fixed at `1.2m` depth with 30ms raycast interval.
  - Non-fusing mode prevents accidental clicks while reading slides.
- **Bluetooth Controller & Keypad Support**:
  - Global `keydown` listener capturing `Enter`, `Space`, `KeyCode 66`, `KeyCode 96`, `KeyCode 23`.
  - Triggers click on whatever element the gaze cursor is currently aimed at.

---

### 5. 📡 Real-Time WebRTC Media Pipeline

#### A. Server Architecture (`alpha.jitsi.net`)
- **No 5-Minute Timeout**: Unlike `meet.jit.si` which kicks users after 5 minutes, `alpha.jitsi.net` provides open, unlimited WebRTC rooms.
- **Dual Connection Transport**:
  - Primary: `wss://alpha.jitsi.net/xmpp-websocket?room=VRClassroom_<roomCode>`.
  - Fallback: `https://alpha.jitsi.net/http-bind?room=VRClassroom_<roomCode>` (BOSH HTTP long-polling).

#### B. Media Flow
1. **Teacher $\rightarrow$ Student Audio**:
   - WebRTC remote audio track attached to dynamic `<audio autoplay playsinline>`.
2. **Student $\rightarrow$ Teacher Audio**:
   - Local microphone captured via `JitsiMeetJS.createLocalTracks({ devices: ['audio'] })`.
   - Respects local and global teacher mute flags.
3. **Teacher Screen Sharing $\rightarrow$ 3D Presentation Board**:
   - Incoming desktop video track (`getVideoType() === 'desktop'`) attached to hidden `<video id="teacher-video">`.
   - Wrapped into a `THREE.VideoTexture` with `LinearFilter` and `RGBAFormat`.
   - Applied to `#screen-board` 3D plane (`width: 5.2, height: 2.9`).
   - 33ms interval loop keeps `videoTex.needsUpdate = true` at 30 FPS.

---

### 6. 🔥 Firebase Realtime Cloud Backend

#### A. Database Schema (`https://immersivevrclassroom-default-rtdb.firebaseio.com/`)
- `/users/{uid}`:
  - `email`: User's login email.
  - `fullName`: Display name shown on roster and avatar.
  - `role`: `"teacher"` | `"student"`.
  - `avatarId`: Selected 3D avatar preset.
- `/classes/{classId}`:
  - `subject`: Name of subject (e.g. Computer Science).
  - `section`: Class section.
  - `teacherId`: UID of owner teacher.
  - `enrolledStudents`: Map of enrolled student emails.
- `/enrollments/{studentUid}/{classId}`:
  - Fast-lookup index for classes assigned to student.
- `/sessions/{roomCode}`:
  - `teacherId`: Owner UID.
  - `status`: `"active"` | `"closed"`.
  - `isMuted`: Global mute boolean.
  - `screenShare`: `{ active: boolean, timestamp: number }`.
  - `whiteboard/strokes/{strokeId}`:
    - `color`: Hex color string.
    - `size`: Pen brush radius.
    - `points`: Array of normalized `{ x, y }` coordinates.
  - `participants/{studentUid}`:
    - `displayName`: Student name.
    - `isMuted`: Mic status.
    - `raisedHand`: Boolean.
    - `joinedAt`: Timestamp.
    - `lastSeenAt`: Heartbeat timestamp.
  - `participantHistory/{studentUid}`: Permanent log with `leftAt`.
- `/attendance/{roomCode}/{studentUid}`: Official archival records.

#### B. Security Rules (`database.rules.json`)
- Users can only edit their own profile.
- Only the teacher who created a class or session can mutate session state.
- Students can only mutate their own participant record (`isMuted`, `raisedHand`, `lastSeenAt`).

---

### 7. 🏛️ 3D Photogrammetry Auditorium Assets
- **`Scaniverse.glb` (21.9 MB)**:
  - High-fidelity photogrammetry scan of a physical lecture hall.
  - Scaled and rotated to place student cameras directly in the prime student seating area.
- **`scaniverse/classroom360.jpg` & `scaniverse/environment.obj`**:
  - Lightweight fallback assets for low-end device rendering.
