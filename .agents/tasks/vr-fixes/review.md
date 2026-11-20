# Teacher active classes, stale-session cleanup, idempotent enrollment, and VR button redesign

The change makes the teacher Android app list classes with the same `teacherId` query the web dashboard uses, through one realtime listener. It adds a teacher heartbeat (`sessions/{code}/lastActiveAt`, 30 s) with a 3-minute staleness rule shared by Android and the three HTML dashboards. Teacher screens close stale sessions, and student and join screens refuse them. Enrollment writes become transactions keyed by student uid, with in-flight guards and de-duplicated roster display. `vr_classroom.html` gets a labelled, grouped 2D control bar, a restyled fullscreen-focus bar, and a redrawn 3D console. Everything is uncommitted, and the user's earlier edits are intact.

Watch for: (1) the stale check compares the device clock with a server-written `lastActiveAt`, so a device whose clock runs more than 3 minutes fast would see live sessions as stale (**likely**, non-blocking); (2) the heartbeat lives only in `TeacherSessionActivity` with no foreground service, so a teacher whose app is frozen in the background for over 3 minutes loses the class (**possible**, non-blocking); (3) the redesigned 3D console was verified from the real canvas code and geometry, but not by aiming a headset camera at it in the live scene (**confirmed** gap, non-blocking).

**Verdict**: APPROVED

## High-level view

Issue 1 was a data-source problem. The Android list read only `users/{uid}/classes`, which classes created on the web never populated, and rendered from one-shot reads. It now queries `classes` by `teacherId` with a realtime listener, sorts live classes first, shows a live count and surfaces errors. The `teacherId` index is added to `database.rules.json`, which still needs deploying.

Issue 2 is solved with a heartbeat and a staleness rule. Teacher clients write `lastActiveAt` every 30 s. Anything silent for more than 180 s is treated as not running. Only teacher clients can write session state under the rules, so teacher screens do the actual closing (on open, on every class snapshot and every 60 s). Students and join screens only refuse and display. The constants live in `SessionLiveness.java` and in one marked `SESSION_LIVENESS` block per HTML copy.

Issue 3 had two sources. The stored keys were already per-uid, so the visible duplicates came from the web roster re-rendering and appending asynchronously, plus listeners that were never removed. The roster now builds one render per token and removes its listeners. All four enrollment writers use a create-if-absent transaction plus an unconditional write of the student's index entry, behind an in-flight guard.

Issue 4 is confined to `vr_classroom.html`. Every element ID and `onclick` is preserved. The ID and handler sets are identical to HEAD except for the user's own additions (`teacher-avatar-*`, `teacher-nameplate`). The 2D bar is grouped, labelled, 56 px high and has hover, focus, disabled and toggled states. Its screenshots show no overlap in landscape, portrait and stereo layouts.

<details>
<summary>Issues (6)</summary>

1. **Clock skew in stale check** (likely, non-blocking) — `lastActiveAt` is `ServerValue.TIMESTAMP` but the comparison uses the device `Date.now()`/`System.currentTimeMillis()` in `SessionLiveness`, `StudentHomeActivity`, `JoinSessionActivity` and the web sweep. Consider a server-time offset (`.info/serverTimeOffset`) or a larger margin.
2. **Heartbeat depends on a live activity** (possible, non-blocking) — if Android freezes or kills the process while the teacher is in another app or the screen is off, the session goes stale after 3 minutes. Check on a device with the screen locked or the app backgrounded for 4+ minutes. A foreground service is the fix if it fails.
3. **3D console not checked in the scene** (confirmed gap, non-blocking) — the panel grew from 2.8 m to 3.2 m at 2.3 m distance, so outer buttons sit about 33° off-axis. Look at it once on a device and shrink the pitch if needed.
4. **Rules index not deployed** (non-blocking) — run `firebase deploy --only database`. The query works without it but filters client-side.
5. **D-pad order differs from visual order** (confirmed, non-blocking) — reorder `VR_BUTTON_ACTIONS` and the `selectedVRButtonIndex` mapping to match the on-screen layout, or accept it.
6. **Legacy sessions without `teacherId`** (possible, non-blocking) — the session half of the auto-end is rejected by the rules and falls back to a class-only update. The session stays `active` but is hidden by the staleness check. This is acceptable but worth knowing.

</details>

<details>
<summary>Details</summary>

## Teacher-only closing and the stale rule

```
 teacher client ──every 30 s──▶ sessions/{code}/lastActiveAt
 teacher screens (open, snapshot, 60 s sweep) ──▶ if no heartbeat > 180 s:
        one multi-path update: session closed + endReason, class idle + activeSessionCode cleared
 students / join / VR ──▶ read only, refuse stale sessions
```

The rules allow only the session's teacher to write the session, so students cannot close anything. The design respects that. The multi-path update includes session paths only when the session node exists. If the update is rejected, a class-only retry frees the class, which covers legacy sessions without `teacherId`. When no timestamp exists at all the session counts as not stale, so missing data cannot end a lesson. The `onDisconnect` write only stamps `teacherDisconnectedAt` and does not end the class, so a short network drop does not end a lesson.

Clock skew is the weak point (issue 1). The heartbeat value is server time, the staleness comparison uses the local clock, and `updatedAt`/`startedAt` written by Android are local clock too. A teacher phone with a clock more than 3 minutes ahead would have its own dashboard close its live class, but only while the dashboard is in the foreground, because the sweep runs only between `onResume` and `onPause`. A student phone cannot close anything, but it would hide a live class from itself.

The heartbeat ties to the activity lifetime (issue 2). `TeacherSessionActivity` keeps beating through `onStop` and stops in `onDestroy`, which is a deliberate choice. Without a foreground service, it relies on the process staying scheduled.

Sessions from older builds have no heartbeat and are judged by `startedAt`. One older than 3 minutes is closed on the first sweep. The coder documented this trade-off.

## Web dashboard and roster rendering

`startClassLive` now also writes `teacherId`, `lastActiveAt`, `updatedAt`, and clears old end markers. The room code is reused across sessions, so stale `endReason` would otherwise mislead the Android status listener. The browser heartbeat is skipped when `window.AndroidBridge` exists, because the native activity beats instead. The sweep skips `activeLiveClassId`, so a class this page is running is not closed by its own sweep.

The roster fix removes the duplicates at their source: a single token-guarded render, all profile lookups resolved together, and listeners removed on every class change. The three HTML copies stay in sync. `index.html` and `dashboard.html` are byte-identical, and `assets/teacher_dashboard.html` differs only by the user's `submitCreateClass` hunk.

## Android enrollment

The transaction aborts if the node exists, so the original `enrolledAt` is kept, and the `enrollments/{uid}/{class}` index is rewritten either way, which heals a missing entry. The Android roster also skips a second row with the same normalised email. Existing duplicate records are not deleted (display-only dedupe).

## VR controls

The 2D bar is `width: max-content` with a viewport cap. Portrait wraps to two rows and sits above A-Frame's fullscreen button, and stereo mode shrinks to icon-only 48 px buttons. The fullscreen focus bar uses 44 px minimum targets. The 3D hit-target planes are now invisible (opacity 0) and the canvas texture draws the look. The existing `setAttribute('material','color', ...)` calls still run against the invisible planes, so the recenter flash no longer shows (harmless).

The D-pad order still follows `VR_BUTTON_ACTIONS` (screen, board, mic, hand, recenter, leave), but the visual left-to-right order is now screen, board, recenter | mic, hand, leave. Stepping with the D-pad therefore jumps from board to mic, skipping recenter, and the selection highlight does not move left to right (**confirmed**, non-blocking). The coder disclosed this.

## Test coverage

`SessionLivenessTest` covers the threshold boundary, field precedence, legacy fallback, status normalisation and `buildEndUpdates`. The coder reports a passing build and 9 test classes with 0 failures, and a Node harness evaluates the web liveness block of each HTML copy. Not tested: any live Firebase behaviour (realtime list, heartbeat writes, auto-end, enrollment races), the 3D console in the running scene, and a real device in Cardboard split. The manual checklist in `verification.md` covers these.

</details>

<details>
<summary>File map</summary>

- `TeacherDashboardActivity.java`: realtime `teacherId` query, live verification, sweep, idempotent enrollment, roster dedupe
- `TeacherSessionActivity.java`: heartbeat, `onDisconnect` stamp, status listener, `onDestroy`
- `StudentHomeActivity.java`, `JoinSessionActivity.java`: refuse stale sessions, 30 s idle timer
- `SessionLiveness.java` (new), `SessionLivenessTest.java` (new): shared constants and logic with tests
- `strings.xml`: three new strings
- `database.rules.json`: `teacherId` index on `classes`
- `dashboard.html`, `index.html`, `assets/teacher_dashboard.html`: liveness block, sweep, heartbeat, roster rewrite, enrollment transaction
- `assets/vr_classroom.html`: 2D bar, focus bar, 3D console redesign (user's gaze-fuse and teacher avatar edits kept)

Full diff: `git diff` in the repo root. Untracked `.agents/` holds the task evidence. `Teacher-Web-Dashboard/.firebase/` was already untracked.

</details>
