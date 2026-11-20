# Verification: vr-fixes

Nothing was committed or pushed. All changes are in the working tree. The pre-existing user edits (gaze-fuse 2000 ms, teacher avatar in `vr_classroom.html`; `submitCreateClass` in `dashboard.html`/`index.html`; `.idea/deploymentTargetSelector.xml`) are intact. `.idea` was not touched.

## (a) Android build and unit tests
Command (JDK 17 from `~/.jdks/jbr-17.0.14`, SDK present, `--offline`):

    cd Teacher-Student-Android-App && JAVA_HOME=/home/mujtaba/.jdks/jbr-17.0.14 ./gradlew --offline assembleDebug testDebugUnitTest --console=plain

Result: `BUILD SUCCESSFUL`, exit 0. Test XML reports: 9 classes, 0 failures, 0 errors, 0 skipped. That includes the new `SessionLivenessTest` (9 tests), `TeacherDashboardActivityTest` (16) and `JoinSessionActivityTest`.

Not run (needs a real Firebase project and a device): realtime behaviour of the teacher list, heartbeat writes, auto-end, enrollment races. These are covered by the manual checklist in "Follow-ups".

## (b) JS syntax and visual checks
- `node .agents/tasks/vr-fixes/check-inline-scripts.js` on `Teacher-Web-Dashboard/dashboard.html`, `index.html`, `assets/teacher_dashboard.html`, `assets/vr_classroom.html`: all OK (exit 0).
- `database.rules.json` parses as JSON.
- Invariants: `cmp index.html dashboard.html` reports identical. `diff dashboard.html assets/teacher_dashboard.html` shows only the user's original `submitCreateClass` hunk.
- Headless Chrome (`google-chrome --headless=new`, A-Frame loads from the CDN, scene renders). Screenshots in this folder:
  - `vr-hud-844x390.png` (landscape phone): one row, grouped `Mic Hand | Recenter VR Screen Board | Leave`, icon + 12 px bold label, buttons 56 px high, no overlap with `#hud-info`.
  - `vr-hud-390x844.png` (portrait): wraps to two rows, dividers hidden, bar sits above A-Frame's bottom-right fullscreen button (found overlapping in the first screenshot and fixed with a `max-width: 560px` offset).
  - `vr-hud-1280x720.png` (desktop).
  - `vr-hud-stereo-844x390.png` (copy of the page with `<body class="stereo">`): compact icon-only single row, 48 px buttons.
  - Bug found and fixed from the first screenshot: `left:50%` shrank the bar to half the screen width and forced a wrap. Fixed with `width: max-content; max-width: calc(100vw - 24px)`.
- 3D console: `vr-console-canvases.png` is a harness that runs the real `roundRect`/`drawVR*`/`render*Canvas` code sliced out of `vr_classroom.html` and shows all six buttons in four states (default, expanded+live+raised, D-pad selected, hovered). Text is 72 px title / 44 px state label / 40 px key badge on a 512 px canvas, opaque fills with at least 4.5:1 white-text contrast, key badge top-left, no overlap with the icon. I did not aim the headset camera at the console in the live scene, so its placement in the scene (3.2 x 0.98 m at 2.3 m) is verified by geometry only, not by a screenshot. In the portrait screenshot the top edge of the console is visible at the bottom of the frame.
- Touch targets: `.hbtn` min 64x56 (48 px high on `max-height: 480px`, 48x48 in stereo); `.fsbtn` min-height 44 px.

## (c) Staleness / active filter logic
`node .agents/tasks/vr-fixes/test-web-liveness.js` evaluates the `// <session-liveness>` block of each of the three HTML copies in `vm`. PASS for all three:
- exactly 180000 ms is not stale, 180001 ms is stale
- latest of `lastActiveAt`/`updatedAt`/`startedAt`/`createdAt` wins, legacy sessions fall back to `startedAt`/`createdAt`
- no timestamps means not stale
- `live`/`LIVE`/`in_session`/`active` are live, `idle`/`closed`/empty are not; `ended` is not running
- sweep decision: heartbeating session KEEP; 10 min silent, closed, or missing session END

The Java side is the same logic in `SessionLiveness` and is covered by `SessionLivenessTest` (boundary equal/+1 ms, field precedence, legacy fallback, status normalisation, `buildEndUpdates` with/without class id and with a missing session).

## (d) Every write to the enrollment data
| Path written | Where | Why it is idempotent |
|---|---|---|
| `classes/{c}/enrolledStudents/{uid}` create | `TeacherDashboardActivity.writeEnrollment` | Key is the student uid. `runTransaction` aborts if the node exists, so the original record and `enrolledAt` are kept. In-flight set keyed `classId|email` plus a disabled "Enrolling..." button. |
| `enrollments/{uid}/{c} = true` | same, in the transaction's `onComplete` | Fixed key, constant value. Runs for new and already-enrolled cases and heals a missing index entry. |
| `classes/{c}/enrolledStudents/{uid}` create | `submitEnrollStudent` in `dashboard.html`, `index.html`, `assets/teacher_dashboard.html` | Same transaction (`current ? undefined : {...}`), `enrollInFlight` flag, submit button disabled while running, first account with `role === 'student'` chosen. |
| `enrollments/{uid}/{c} = true` | same | `set(true)` on a fixed key. |
| removals (`null`) | `removeStudentFromClass`, `deleteClass` (Android); `removeStudentFromRoster`, `confirmDeleteClass` (web) | Unchanged. Deleting an absent key is a no-op. |

A grep over Java, HTML, JS, C# and JSON found no other writer (Unity, `functions/`, `AgoraTokenServer/` do not write enrollments; the rules stop students from self-enrolling).

Display dedupe: Android roster skips a second row with the same normalised email (uid dedupe already existed). Web `renderRosterRows` builds one `Map` per uid, resolves all profiles with `Promise.all`, and only then clears and fills `tbody` once, guarded by `rosterRenderToken`. There is no code path that appends rows outside that guard. Roster listeners are tracked in `rosterListeners` and `.off()`-ed on every class change; session listeners are re-attached only when `activeSessionCode` changes.

## Per issue

### 1. Teacher app shows no active classes
- Root cause (from code, not reproducible without the live project): the Android list was built only from `users/{uid}/classes`. Classes created by older web builds (and by the unedited `assets/teacher_dashboard.html`) never got that entry, so they never appeared. Cards came from a one-shot read, so status changes were not pushed. Liveness was read only from `classes/{id}/status`. Web `isLive` only accepted `live`, so classes started from Android (`in_session`) looked idle on the web. `onCancelled` was empty.
- Fix: query `classes` by `teacherId` (same as the web) with one realtime listener, live-first sorting, live-count header, visible error toast, listener detached in `onStop` and re-attached in `onResume`, expanded rosters preserved across re-renders. Web `isLiveStatus` accepts `live`/`in_session`/`active`. Android history lists `closed` and `ended`.
- Files: `TeacherDashboardActivity.java`, `strings.xml`, `database.rules.json`, `dashboard.html`, `index.html`, `assets/teacher_dashboard.html`.

### 2. A class that is not ended keeps running
- Root cause: nothing ever ended a session implicitly. No teacher heartbeat, no staleness check, and `TeacherSessionActivity` had no `onDestroy`, so pressing Back left `sessions/{code}.status = active` and `classes/{id}.status = in_session` forever. The teacher app also re-opened any `active` session on launch.
- Fix: constants in `SessionLiveness.java` (heartbeat 30 s, stale after 3 min, sweep 60 s) and the `SESSION_LIVENESS` block in each HTML copy. Android `TeacherSessionActivity` writes `lastActiveAt` every 30 s while the session status is active, stops on `onDestroy` or when the session is closed, and arms an `onDisconnect` that only stamps `teacherDisconnectedAt` (diagnostic; it does not end the class). The web dashboard does the same when it runs the class itself (skipped inside the Android WebView). Teacher screens sweep on open, on every class snapshot and every 60 s, and close stale sessions (`status: closed`, `endReason: stale_timeout`, class set to idle with `activeSessionCode` cleared; class-only retry if the session write is rejected). `restoreActiveSession` no longer re-opens stale sessions and closes them. Students: `StudentHomeActivity` (verify room code, class card state, a 30 s timer that flips a card to idle when the heartbeat stops) and `JoinSessionActivity` refuse stale sessions. Web `startClassLive` now also writes `teacherId` (the rules and `issueAgoraToken` require it), `lastActiveAt`, `updatedAt`, and clears old end markers.
- Files: `SessionLiveness.java` (new), `SessionLivenessTest.java` (new), `TeacherDashboardActivity.java`, `TeacherSessionActivity.java`, `StudentHomeActivity.java`, `JoinSessionActivity.java`, `strings.xml`, the three HTML dashboards.
- Behaviour to know about: only teacher clients can write session/class status (rules), so students and VR clients can refuse and display but not close. Sessions from older builds have no heartbeat and are judged by `startedAt`, so one older than 3 minutes is closed on the first sweep. A teacher offline for more than 3 minutes can have the session closed by another teacher client.

### 3. Duplicate student enrollment
- Root cause: the stored keys were already deterministic (`enrolledStudents/{uid}`), so the duplicates were mostly in the display and the write races. Web roster `renderRosterRows` cleared `tbody` and then appended rows from async per-student lookups, and it ran once per class/participants/attendance event, so rows multiplied (about 2x to 3x with an active session). The `classes/{id}` listener was never removed, so each class re-selection stacked more. Android did check-then-write behind a dialog that closed immediately; web had no existing check and no in-flight guard and took the last matching user without checking the role.
- Fix: see table in (d).
- Files: `TeacherDashboardActivity.java`, `strings.xml`, `dashboard.html`, `index.html`, `assets/teacher_dashboard.html`.
- No data is deleted by this change.

### 4. VR buttons not neat
- Root cause: the 2D bar was seven icon-only 48 px circles with low-contrast fills (white on `#22c55e`/`#f59e0b`), no labels, no hover/focus/disabled states, and `left:50%` with `border-radius: 99px` overflowed phones and straddled the stereo divider. The focus overlay used inline-styled 33 px buttons with 13 px text. The 3D console used 24-30 px canvas text (about 0.5 degrees at 2.3 m), a badge pill overlapping the icon, long "Press [..]" sentences, no grouping and no hover state.
- Fix: new `.hbtn`/`.hlabel`/`.hsep`/`.fsbtn` styles with grouped rows, labels, distinct hover/active/focus/disabled/toggled states, landscape, portrait and stereo (`body.stereo`) variants; `syncFocusButtons2D()` marks the expanded view; mic/hand labels follow state. 3D console redrawn as a 3.2 x 0.98 m panel with VIEW and CLASS groups, 0.44 m buttons, opaque high-contrast fills, key badge top-left, 72/44 px labels, hover state through `setVRHover`. All element IDs, `onclick` attributes, `vr-btn-click` actions, `VR_BUTTON_ACTIONS` order and `selectedVRButtonIndex` mapping are unchanged (so D-pad order is no longer left-to-right visually: it follows screen, board, mic, hand, recenter, leave). The long key-hint line under the console header was removed (key hints are on the buttons).
- Files: `assets/vr_classroom.html` only. `student.html`, `classroom.html` and the Unity project were left alone because none is clearly "VR mode" in the app; tell me if one of them was meant.

## Follow-ups for you
1. Deploy rules: `cd Teacher-Student-Android-App && firebase deploy --only database` (adds the `teacherId` index on `classes`; the query also works without it but filters client-side). No other rule change is needed.
2. Deploy web: `cd Teacher-Web-Dashboard && firebase deploy --only hosting`. Then rebuild and install the Android app.
3. Optional cleanup of existing duplicate enrollments (not run, nothing deleted): list `classes/{c}/enrolledStudents` entries whose `users/{uid}.email` repeats within one class, and remove the extra one with the roster "Remove" button (it also clears `enrollments/{uid}/{c}`). Because the display now dedupes by uid and email, this is cosmetic.
4. Manual checklist (needs the live project and a device):
   a. Create a class on the web: it appears in the Android teacher list within about a second.
   b. Start a class from Android: the web card shows LIVE (not IDLE). Press Back without ending, wait 3-4 minutes: the class turns idle in the teacher list and on the student card, and relaunching the app does not re-open it.
   c. Keep a session open for 5 minutes: `sessions/{code}/lastActiveAt` advances every 30 s and the class stays live.
   d. Enroll the same email twice quickly on Android and on web: one `enrolledStudents/{uid}`, one roster row, the second attempt says already enrolled. Switch classes on the web roster several times with an active session: rows do not multiply.
   e. Open the VR page on a phone in portrait, landscape and Cardboard split; aim at the 3D console and check readability and hover.
5. Not changed on purpose: token endpoints (`functions/index.js`, `AgoraTokenServer/server.js`) and Unity do not check staleness; the Android app is the only join path I found. A server-side check there is an optional follow-up.
6. Observation, not changed (user's uncommitted work): the teacher avatar sync in `vr_classroom.html` uses `'avatar_config:'.length()`; a string has `.length`, not `.length()`, so that branch throws inside its `try/catch` and does nothing.
