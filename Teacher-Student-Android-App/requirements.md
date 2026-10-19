# Requirements — Immersive VR Classroom (Production Refactor)

## 1. Overview

The Immersive VR Classroom is a Google Cardboard–based stereoscopic VR Android
application for live, instructor-led lessons. It serves **mixed education**:
secondary (high school) and higher education (university) cohorts in the same
product. The app renders a WebXR/A-Frame scene inside an Android WebView,
streams the teacher's screen, mirrors a shared whiteboard, carries live audio,
and lets students interact through gaze and a Bluetooth remote.

**Target device profile**

- Android phone (API 24+) seated in a Google Cardboard / generic VR headset.
- Stereoscopic (side-by-side, barrel-distorted) rendering via WebXR with the
  `webxr-polyfill` fallback for devices without native WebXR.
- Optional Bluetooth remote / gamepad as a secondary input to gaze.

This refactor exists to take the current prototype to a **production-ready**
state by resolving three blocking defects and hardening the surrounding
experience (UI, audio, networking).

## 2. Critical Blocking Issues (must be fixed)

| ID | Issue | Observed behavior | Impact |
|----|-------|-------------------|--------|
| **B1** | 360° background not visible | The `a-sky` / environment sphere renders as a black void when entering VR mode | Breaks immersion entirely; the classroom has no environment |
| **B2** | Controllers / HUD buttons too small | On-screen VR buttons render far too small to target with the gaze cursor | Students cannot reliably activate controls |
| **B3** | Whiteboard is black | The whiteboard surface shows a black texture instead of the teacher's strokes | Core teaching surface is unusable |

All three must be resolved and verified on a real Cardboard device before this
refactor is considered done.

## 3. Functional Requirements

### FR-1 VR Rendering
- FR-1.1 Render the scene stereoscopically (side-by-side) when VR mode is entered.
- FR-1.2 Display a 360° environment sky sphere that is visible in both mono and VR modes.
- FR-1.3 Maintain correct culling/LOD so the sky is never culled or shown as a black void.
- FR-1.4 Support WebXR natively, falling back to `webxr-polyfill` on unsupported devices.

### FR-2 Screen Share
- FR-2.1 Receive and display the teacher's shared screen on an in-scene surface.
- FR-2.2 Keep the shared screen sharp and legible (no excessive blur or downscaling).
- FR-2.3 Recover the stream automatically after a transient network drop.

### FR-3 Whiteboard Sync
- FR-3.1 Render whiteboard strokes to an off-screen canvas and project it as a scene texture.
- FR-3.2 Subscribe to Firebase incremental updates (`child_added`) and apply new strokes in order.
- FR-3.3 Force texture refresh (`needsUpdate`) on each applied update so changes appear live.
- FR-3.4 Reconstruct full whiteboard state on join/reconnect.

### FR-4 Audio
- FR-4.1 Deliver live teacher audio to all students.
- FR-4.2 Survive transient network drops with automatic audio reconnect.

### FR-5 Input
- FR-5.1 Provide a gaze cursor with visible fuse/dwell feedback.
- FR-5.2 Accept Bluetooth remote / gamepad select as an equivalent to gaze-fuse.
- FR-5.3 All interactive controls must be reliably targetable at headset viewing distance.

### FR-6 Professional UI
- FR-6.1 Apply a professional color scheme: blue (`#6366f1` / `#3b82f6`),
  gray (`#1e293b`), white, with red (`#ef4444`) reserved for alerts/destructive actions.
- FR-6.2 Consistent, legible typography sized for in-headset reading.
- FR-6.3 Hand-raise request and acknowledgement notifications.
- FR-6.4 Visible connection/status indicator.

### FR-7 Error Handling
- FR-7.1 Detect network, media, and Firebase errors without crashing the scene.
- FR-7.2 Surface non-blocking status to the user (e.g. "Reconnecting…").
- FR-7.3 Auto-recover where possible; degrade gracefully where not.

## 4. Non-Functional Requirements

- **NFR-1 Performance:** sustain **60 FPS** in stereoscopic mode on target hardware.
- **NFR-2 Load time:** scene interactive within **3 seconds** on a warm connection.
- **NFR-3 Latency:** whiteboard/screen update latency **< 500 ms** end to end.
- **NFR-4 Reliability:** survive transient (≤ 30 s) network loss with silent auto-reconnect.
- **NFR-5 Compatibility:** Android API 24+, WebView-based, Cardboard-class optics.
- **NFR-6 Accessibility:** sufficient contrast and target sizing for in-headset use.
- **NFR-7 Maintainability:** scene config and color tokens centralized, not scattered inline.

## 5. Success Criteria

The refactor is accepted when **all** of the following hold on a real Cardboard device:

- [ ] **No black void** — 360° environment is visible in VR mode (resolves B1).
- [ ] **Side-by-side layout** — correct stereoscopic split and distortion.
- [ ] **Clickable buttons** — HUD controls are large enough to be reliably activated by gaze and Bluetooth remote (resolves B2).
- [ ] **Sharp screen & whiteboard** — shared screen and whiteboard render clearly, not black (resolves B3).
- [ ] **Auto-reconnect** — audio, screen share, and whiteboard recover silently after a transient drop.
- [ ] **60 FPS** sustained in stereoscopic mode.
- [ ] Scene interactive within 3 s; update latency < 500 ms.
