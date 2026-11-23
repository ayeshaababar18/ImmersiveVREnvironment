# Design Document: VR Class Fixes

## Overview

This design implements the five fixes in `requirements.md` for the VR Classroom system: enrollment by email or student ID, gamepad / Cardboard remote input, teacher mute lock with raise hand, an accurate "Active in VR" status, and a reliable teacher flow with Jitsi moderator rights.

The code is plain Java (Android) and inline JavaScript inside HTML files (web and Android WebView). There is no JS build step and no shared module system. The design therefore does two things to keep the web and Android copies in step (Requirement 8):

1. Logic that can be tested is written as **pure functions inside marker blocks** (`// <vr-class-fixes:NAME>` ... `// </vr-class-fixes:NAME>`), following the existing `<session-liveness>` marker convention in `teacher_dashboard.html`. A parity script checks that the block text is byte-identical in every copy that carries it.
2. Each pure block has a small Java twin where Android needs the same rule. Both twins are tested with the same JSON test vectors.

Language for code samples: JavaScript for the HTML files, Java for the Android classes.

## Confirmed Findings in the Current Code

The three items you asked me to confirm, plus defects found on the way. Everything here comes from reading the code. Nothing was run on a device.

### F1. Where the student ID / roll number is stored (Requirement 1, criterion 10)

| Question | Finding |
|---|---|
| Field | `users/{uid}/universityId` (string, free text) |
| Written by | `ProfileEditActivity.saveProfileData()`, `updates.put("universityId", registrationId)`. Read back in the same class. |
| UI | `etRegistrationId`, hint "University Registration / Employee ID" (`hint_registration_id`). Required and non-empty on save. No format check, no case normalization. |
| Written at account creation? | **No.** `RegisterActivity.saveUserToDatabase()` writes only `fullName`, `displayName`, `email`, `role`, `emailVerified`. |
| Queryable? | **No.** `database.rules.json` has `users/.indexOn: ["email"]` only. Nothing in the repo queries `universityId`. |
| Shared with teachers | Yes. The same field holds a teacher's employee ID. |

Consequence: criterion 10 is not met today, and no student can be found by ID. The design adds the ID at registration, adds a normalized key field, and adds database indexes.

### F2. Exact gamepad button indices (Requirement 3)

Source: `Teacher-Student-Android-App/app/src/main/assets/vr_classroom.html`, function `pollGamepad()` (polled by `setInterval(pollGamepad, 16)`). The code does not read `gamepad.mapping`. The indices below follow the W3C standard layout.

Classroom mode (not in focus view):

| Index | Physical button | Current action |
|---|---|---|
| 0 | A | Click the targeted element (`triggerVRClick()`), else the D-pad selected button |
| 1 | B | Toggle hand |
| 2 | X | Toggle screen focus |
| 3 | Y | Toggle board focus |
| 4 | L1 | Toggle mic (`toggleMute()`) |
| 5 | R1 | Toggle hand |
| 8, 9 | Select, Start | Recenter (`fixScreen()`) |
| 12 / 13 | D-pad up / down | Camera pitch +5 / -5 degrees |
| 14 / 15 | D-pad left / right | Move the HUD selection (`navigateVRConsole(-1 / +1)`) |

Focus view: 0, 1, 6, 7 exit focus; 2 and 3 toggle screen / board focus; 4 toggles mic. Sticks (axes 0 to 3) rotate the camera.

Android also forwards native key codes to `window.onNativeKey(code, isDown)` from `StudentSessionActivity.dispatchKeyEvent`: `96` A, `97` B, `99` X, `100` Y, `102` L1, `103` R1, `108` Start, `109` Select, `21` / `22` D-pad left / right, `23` / `66` / `62` / `160` select-like keys, `24` / `25` volume up / down (mic / hand). A DOM `keydown` listener covers keyboards.

There is **no menu** in the VR_Classroom today. The HUD labels (`[L1]` on mic, `[B]` on hand, `[START]` on recenter) are drawn in the 3D console. `student.html` (web) has no gamepad, `onNativeKey` or `laser-controls` code at all.

### F3. How the Jitsi moderator role is obtained in the teacher flow (Requirement 7)

| Item | Finding |
|---|---|
| Domain | `meet.jit.si` (public instance). `new JitsiMeetExternalAPI("meet.jit.si", options)` in `teacher_dashboard.html` (`initJitsiMeetScreen`) and `JitsiMeetExternalAPI(domain, ...)` with `domain = 'meet.jit.si'` in `classroom.html`. |
| Room name | `('vrclassroom_' + code).toLowerCase()` in both the teacher pages and the student pages. |
| JWT | `generateJaaSToken()` builds an RS256 token with `moderator: true`, but the option is disabled: `// // jwt: jwtToken,`. The token is computed and discarded. JaaS tokens only work on `8x8.vc` with a room prefix, so they could not take effect on `meet.jit.si` anyway. |
| Where moderator comes from today | Not set explicitly anywhere. The teacher is moderator only if `meet.jit.si` grants it (first participant in the room, or the host sign-in that the public instance shows). The code never checks the outcome. There is no `participantRoleChanged` listener, no `kickParticipant` / `muteRemoteParticipant` / `muteEveryone` call, and no role gating. |
| How mute / kick work today | Not through Jitsi. They write Firebase flags (`isMuted`, `mutedByTeacher`, `kicked`) that the student clients obey. |
| Android "web login" | `teacher_dashboard.html` hides its sign-in overlay when `window.AndroidBridge` exists. Authentication is the native Firebase sign-in. The WebView's own Firebase JS has no signed-in user (`currentAuthUser` stays null). A separate web login step does not exist in the Android flow today. |
| Token_Server | `AgoraTokenServer/server.js` only issues Agora RTC tokens. It issues no Jitsi credentials. |
| WebView lifecycle | `TeacherSessionActivity` has no `configChanges` and no `onSaveInstanceState`, so a rotation recreates the activity and reloads the page (and the Jitsi session). `StudentSessionActivity` does declare `configChanges`. |
| `AndroidBridge` timing | `addJavascriptInterface` is called before `loadUrl`, so Requirement 7.2 already holds. |

### F4. Defects that explain the QA failures

| # | Defect | Location | Requirement |
|---|---|---|---|
| D1 | The teacher mute is a one-shot notice. The student client sets `mutedByTeacher` back to `false` right after reacting to it. | `StudentSessionActivity.attachModerationListeners` | 4.5, 4.6 |
| D2 | The student can unmute freely. `setMuteState(false)` and `toggleMute()` write `isMuted=false` with no check. | `StudentSessionActivity.WebAppInterface`, `vr_classroom.html` `toggleMute()` | 4.5 |
| D3 | Rejoin wipes the lock. Both join paths replace the whole participant node with `setValue`, and `StudentHomeActivity.autoJoinAsParticipant` hard-codes `mutedByTeacher=false`. | `StudentHomeActivity`, `JoinSessionActivity` | 4.10 |
| D4 | Mute all only writes the session flag in the Android bridge. Each student reacts to the session flag whenever any session field changes, so the toast repeats on every heartbeat write. | `TeacherSessionActivity.muteAll`, `attachModerationListeners` | 4.2 |
| D5 | Teacher mute writes are several separate `setValue` calls, not one atomic update. | `TeacherSessionActivity.muteStudent` | 4.1, 4.7 |
| D6 | In the Android teacher page, `muteStudent()` / `kickStudent()` / `muteAllStudents()` write through the page's own unauthenticated Firebase JS. They never call `AndroidBridge`, unlike `classroom.html`. | `teacher_dashboard.html` | 4.1, 4.2 |
| D7 | A select press activates a HUD button twice. `executeVRClickOnElement` calls `toggleMute()` / `toggleHand()` directly, then calls `btnEl.emit('click')` and `btnEl.click()`. The `vr-btn-click` component's own click handler runs the same action again. For mic, hand and the focus toggles the two runs cancel out. | `vr_classroom.html` | 2.1, 2.6, 3.2 |
| D8 | Hand state is toggled independently in three places (page `handRaised`, native `isHandRaised`, `StudentHomeActivity.isHandRaised`), so they drift apart. | several | 5.1, 5.2 |
| D9 | "Active in VR" is hard-coded for every student who has no raised hand (`classroom.html`). `teacher_dashboard.html` shows "Attending". `inVR` is not written anywhere. | `classroom.html`, `teacher_dashboard.html` | 6.6, 6.7 |
| D10 | The page's own Firebase JS in `vr_classroom.html` has no auth SDK, so its direct writes (presence, heartbeat) run without a signed-in user and are subject to the `auth != null` rules. All authoritative writes on Android must go through `AndroidBridge`. | `vr_classroom.html` | 5, 6 |
| D11 | The student join check passes when the session has no `classId`, and `JoinSessionActivity` has no enrollment check. `JoinSessionActivity` is declared in the manifest but no code starts it. | `StudentHomeActivity`, `JoinSessionActivity` | 1.11, 1.12 |

### F5. Security issue found (needs your decision, outside this spec's scope)

The JaaS **private key** and key ID are embedded in `teacher_dashboard.html`, `classroom.html`, `dashboard.html` and `index.html`, and are in git history. Anyone with the APK or the web page can sign moderator tokens for that JaaS app. The key is currently unused because `jwt:` is commented out. I recommend revoking the key in the 8x8 console, deleting `jaasPrivateKey` and `generateJaaSToken()`, and, if JaaS is ever adopted, signing tokens on the server. I have not reproduced the key here and the tasks will not touch it unless you ask.

## Architecture

```mermaid
flowchart LR
  subgraph Teacher
    TD[TeacherDashboardActivity / dashboard.html / index.html<br/>enroll, class list]
    TS[TeacherSessionActivity + teacher_dashboard.html<br/>Android live class]
    CR[classroom.html<br/>web live class]
  end
  subgraph Student
    SH[StudentHomeActivity / JoinSessionActivity<br/>join gate]
    SS[StudentSessionActivity<br/>AndroidBridge + Firebase writes]
    VR[vr_classroom.html / student.html<br/>VR scene, HUD, controller]
  end
  FB[(Firebase Realtime DB)]
  JT[meet.jit.si]

  TD -- enrollment writes --> FB
  TS -- mute, lower hand, end --> FB
  CR -- mute, lower hand, end --> FB
  FB -- participants snapshot --> TS
  FB -- participants snapshot --> CR
  SH -- enrollment read, join --> FB
  SS <-- participant node listener --> FB
  VR -- AndroidBridge calls --> SS
  SS -- setTeacherMuteLock, setHandState --> VR
  TS -- iframe API --> JT
  CR -- iframe API --> JT
  VR -- lib-jitsi-meet --> JT
```

### Component changes by requirement

| Req | Component | Change |
|---|---|---|
| 1 | `RegisterActivity`, `activity_register.xml`, `strings.xml` | Add a Student ID field for the student role; validate; store `universityId` and `universityIdKey` at account creation |
| 1 | `ProfileEditActivity` | For students validate the ID format; also write `universityIdKey` |
| 1 | `TeacherDashboardActivity`, `dashboard.html`, `index.html`, `teacher_dashboard.html` | Enrollment accepts email or ID; shared classify / resolve logic; exact messages |
| 1 | `StudentIdentifier.java` (new) | Java twin of the identifier logic |
| 1 | `StudentHomeActivity`, `JoinSessionActivity` | Common enrollment gate and the message "You are not enrolled in this class" |
| 1 | `database.rules.json` | `users/.indexOn` adds `universityIdKey` and `universityId` |
| 2, 3 | `vr_classroom.html`, `student.html` | `controller` block: mapping table, edge detector, cross-source de-dupe, menu overlay, connect notice. Fix D7. |
| 4 | `StudentSessionActivity` | Stop clearing `mutedByTeacher`; forward the lock to the page; guard `setMuteState`. |
| 4 | `StudentHomeActivity`, `JoinSessionActivity` | Merge the existing lock when joining |
| 4 | `TeacherSessionActivity`, `classroom.html`, `teacher_dashboard.html`, `dashboard.html`, `index.html` | Atomic mute / unmute / mute all / unmute all via one update map. `teacher_dashboard.html` calls `AndroidBridge` when present (D6). |
| 4 | `vr_classroom.html`, `student.html` | `micReducer`, locked HUD button, locked VR plane, notice |
| 5 | `StudentSessionActivity`, `vr_classroom.html`, `student.html` | `setHandRaised(boolean)` with `raisedHandAt`; the page follows teacher changes |
| 5 | Teacher rosters | "Has a Question", alert once, ordering, lower-hand action |
| 6 | `StudentSessionActivity`, `vr_classroom.html`, `student.html` | `inVR` written on enter / exit VR, cleared on leave and disconnect |
| 6 | Teacher rosters | One `rosterStatus()` rule |
| 7 | `teacher_dashboard.html`, `classroom.html`, `TeacherSessionActivity` | `TeacherFlow` state machine, moderator detection, gated actions, step log, lifecycle persistence |
| 7 | `vr_classroom.html`, `student.html`, `StudentSessionActivity` | Publish `participants/{uid}/jitsiId` so the teacher can mute / kick the right Jitsi participant |
| 8 | `scripts/check-parity.js` (new), shared test vectors | Block parity, ID preservation, path preservation |

## Components and Interfaces

### 1. Enrollment by email or student ID (Requirement 1)

#### Identifier logic (`enrollment` block, plus `StudentIdentifier.java`)

```js
// <vr-class-fixes:enrollment>
var STUDENT_ID_RE = /^[A-Za-z0-9-]{1,64}$/;

function normalizeIdentifier(raw) {
  return String(raw == null ? '' : raw).trim().toLowerCase();
}

// Returns { kind: 'email' | 'studentId' | 'invalid', value: <normalized>, field: <db child> | null }
function classifyIdentifier(raw, isValidEmail) {
  var value = normalizeIdentifier(raw);
  if (value === '') return { kind: 'invalid', value: value, field: null };
  if (value.indexOf('@') !== -1) {
    return isValidEmail(value)
      ? { kind: 'email', value: value, field: 'email' }
      : { kind: 'invalid', value: value, field: null };
  }
  return (STUDENT_ID_RE.test(value) && /[a-z0-9]/.test(value))
    ? { kind: 'studentId', value: value, field: 'universityIdKey' }
    : { kind: 'invalid', value: value, field: null };
}

// users: array of { uid, role, ... } returned by the queries. Non-students never count.
// Returns { status: 'none' | 'one' | 'many', uid: string | null }
function resolveStudent(users) {
  var seen = {}, uids = [];
  users.forEach(function (u) {
    if (String(u.role || '').trim().toLowerCase() === 'student' && !seen[u.uid]) {
      seen[u.uid] = true; uids.push(u.uid);
    }
  });
  return uids.length === 0 ? { status: 'none', uid: null }
       : uids.length === 1 ? { status: 'one', uid: uids[0] }
       : { status: 'many', uid: null };
}

function buildEnrollmentWrites(classId, uid, name, email, nowMs) {
  var w = {};
  w['classes/' + classId + '/enrolledStudents/' + uid] = { enrolledAt: nowMs, name: name, email: email };
  w['enrollments/' + uid + '/' + classId] = true;
  return w;
}
// </vr-class-fixes:enrollment>
```

The enrollment record shape stays as written today by each client (web writes `email`, `name`, `enrolledAt`; Android writes `enrolledAt`, `source`). The paths do not change (Requirement 8.3). `buildEnrollmentWrites` is the parity target; the transaction that preserves the original `enrolledAt` stays as it is.

The Android twin is `StudentIdentifier.classify(String raw)` and `StudentIdentifier.resolve(List<UserMatch>)`, with `EmailValidator.isValidEmail` as the email check. Both sides read `vr-class-fixes-vectors.json`.

#### Lookup flow

1. `classifyIdentifier`. If `invalid`: show the validation message and run no query (1.8).
2. Query by `field`:
   - email: `orderByChild('email').equalTo(trimmed)`. If the trimmed value differs from its lowercase form, also query `equalTo(lowercase)` and merge by uid. Realtime Database `equalTo` is case-sensitive and existing profiles may store mixed-case emails.
   - student ID: `orderByChild('universityIdKey').equalTo(key)`. For profiles saved before this change that have only `universityId`, also query `orderByChild('universityId').equalTo(trimmed)` and `equalTo(UPPERCASE)`, then merge by uid.
3. `resolveStudent(matches)`:
   - `none`: toast `No student found for <Student_Identifier>` and write nothing (1.6). A match that is a teacher counts as `none`, so the message does not reveal that a teacher account exists.
   - `many`: toast "More than one student matches this ID. Use the student's email instead." and write nothing (1.7).
   - `one`: run the existing transaction on `classes/{classId}/enrolledStudents/{uid}`. If it aborts because the record exists, show "Student already enrolled" and leave the record (1.9). Always re-write `enrollments/{uid}/{classId}` so a missing index entry heals, as today.
4. In-flight guard (`enrollInFlight`) stays as it is.

UI: the Android dialog `EditText` changes from `TYPE_TEXT_VARIATION_EMAIL_ADDRESS` to plain text with the hint "Student email or ID / roll number". The web modal `<input type="email" id="enroll-student-email" required>` becomes `type="text"`; the id stays. The label text changes. The Android string `error_student_not_found` becomes `No student found for %1$s`; `error_already_enrolled` becomes `Student already enrolled`.

#### Storing the ID at account creation (1.10)

- `RegisterActivity`: a new `tilStudentId` / `etStudentId` field, visible only while the Student radio button is selected, validated with `StudentIdentifier` (letters, digits, hyphens, 1 to 64 characters). `saveUserToDatabase` receives it and writes:

  ```java
  userProfile.put("universityId", studentIdRaw.trim());        // as typed, for display
  userProfile.put("universityIdKey", studentIdRaw.trim().toLowerCase(Locale.ROOT)); // for lookup
  ```

  Teachers do not see the field. The existing teacher "Employee ID" flow in `ProfileEditActivity` is unchanged.
- `ProfileEditActivity.saveProfileData`: for a student profile, validate with the same regex and also write `universityIdKey`. Teacher profiles keep today's free-text rule and write no key.
- Existing students: `StudentHomeActivity.loadStudentProfile` writes `universityIdKey` when `universityId` is present and the key is missing (lazy backfill). The legacy `universityId` queries cover students who have not opened the app since the update.
- `database.rules.json`: `"users": { ".indexOn": ["email", "universityIdKey", "universityId"] }`. Deploy before the app update, or the queries run unindexed.

Duplicate IDs are not blocked at registration. Requirement 1.7 handles them at enrollment time. A reservation node (`studentIds/{key}` set by transaction) would prevent duplicates, but it is not required and adds a new path, so it is left out.

#### Join gate (1.11, 1.12)

`EnrollmentGate.check(classId, uid, callback)` reads `classes/{classId}/enrolledStudents/{uid}` and allows the join only if it exists. `StudentHomeActivity.verifyRoomAndJoin` already does this; it changes to the new message. `JoinSessionActivity` gets the same call before it writes the participant node. The message string `error_class_access_denied` becomes `You are not enrolled in this class`.

Pure rule used by the property test:

```js
// <vr-class-fixes:join-gate>
function canJoin(session, enrolledStudentsByClass, uid) {
  var classId = session && session.classId;
  if (!classId) return true; // no class attached: see Open Questions
  var enrolled = enrolledStudentsByClass[classId] || {};
  return Object.prototype.hasOwnProperty.call(enrolled, uid);
}
// </vr-class-fixes:join-gate>
```

Recommended server-side backstop (optional, see Open Questions): add to the `participants/$studentUid` write rule a condition that the session has no `classId` or `classes/{classId}/enrolledStudents/{uid}` exists. This closes the gap for modified clients.

### 2. Controller input (Requirements 2 and 3)

#### Mapping table (3.1)

One table, one action per input. Gamepad-API mapping is keyed by button index; Android key codes are a second section because Android already normalizes them across devices.

```js
// <vr-class-fixes:controller>
var CONTROLLER_MAPPING = Object.freeze({
  // navigator.getGamepads() with gamepad.mapping === 'standard' (3.6)
  gamepadStandard: Object.freeze({
    0: 'select', 1: 'hand', 2: 'focus-screen', 3: 'focus-board', 4: 'mic', 5: 'hand',
    8: 'recenter', 9: 'menu', 12: 'look-up', 13: 'look-down', 14: 'nav-prev', 15: 'nav-next'
  }),
  // any other gamepad.mapping: only index 0 is honored (3.7)
  gamepadOther: Object.freeze({ 0: 'select' }),
  // while a focus view is open (standard layout)
  gamepadFocus: Object.freeze({
    0: 'exit-focus', 1: 'exit-focus', 6: 'exit-focus', 7: 'exit-focus',
    2: 'focus-screen', 3: 'focus-board', 4: 'mic'
  }),
  // android.view.KeyEvent codes from window.onNativeKey
  androidKey: Object.freeze({
    96: 'select', 98: 'select', 23: 'select', 66: 'select', 62: 'select', 160: 'select', 104: 'select', 105: 'select',
    97: 'hand', 103: 'hand', 25: 'hand', 99: 'focus-screen', 100: 'focus-board',
    102: 'mic', 24: 'mic', 109: 'recenter', 108: 'menu', 21: 'nav-prev', 22: 'nav-next'
  })
});

function mapGamepadButton(index, mappingName, inFocusView) {
  var table = inFocusView && mappingName === 'standard' ? CONTROLLER_MAPPING.gamepadFocus
            : mappingName === 'standard' ? CONTROLLER_MAPPING.gamepadStandard
            : CONTROLLER_MAPPING.gamepadOther;
  return Object.prototype.hasOwnProperty.call(table, index) ? table[index] : null;
}

function mapAndroidKey(code) {
  return Object.prototype.hasOwnProperty.call(CONTROLLER_MAPPING.androidKey, code)
    ? CONTROLLER_MAPPING.androidKey[code] : null;
}

// Rising-edge detector. Feed it the pressed flags for one pad on each poll.
function createEdgeDetector() {
  var prev = [];
  return function (pressedFlags) {
    var rises = [];
    for (var i = 0; i < pressedFlags.length; i++) {
      if (pressedFlags[i] && !prev[i]) rises.push(i);
      prev[i] = !!pressedFlags[i];
    }
    return rises;
  };
}

// One physical press can reach the page through several sources (Gamepad API, native key, DOM keydown, touch).
function createActionGate(windowMs) {
  var last = {};
  return function accept(action, nowMs) {
    if (last[action] !== undefined && nowMs - last[action] < windowMs) return false;
    last[action] = nowMs;
    return true;
  };
}
// </vr-class-fixes:controller>
```

Changes from today, flagged for review:

- **Start (index 9 / key 108) becomes Menu.** Today Start and Select both recenter. Select (index 8 / key 109) keeps recenter. The `[START]` badge on the recenter button in the 3D console becomes `[SELECT]`.
- The focus-view overrides move into the same table.

Other buttons keep their current behavior.

#### Dispatch (2.1, 2.2, 2.3, 2.6, 3.2 to 3.5)

All sources feed one function:

```js
function onControllerPress(action, source) {
  if (!actionGate(action, performance.now())) return;     // 2.6 across sources, window 120 ms
  switch (action) {
    case 'select':       return window.triggerVRClick();   // 2.1, 2.2
    case 'mic':          return toggleMute();              // same function the Mic_Button calls (3.2)
    case 'hand':         return toggleHand();              // same function the Hand_Button calls (3.4)
    case 'menu':         return toggleMenu();              // 3.3
    case 'recenter':     return fixScreen();
    case 'focus-screen': return toggleFocus('screen');
    case 'focus-board':  return toggleFocus('board');
    case 'exit-focus':   return exitFocusView();
    case 'nav-prev':     return navigateVRConsole(-1);
    case 'nav-next':     return navigateVRConsole(1);
    case 'look-up':      return rotateCameraBy(0, 5);
    case 'look-down':    return rotateCameraBy(0, -5);
  }
}
```

Sources:

- `pollGamepad()` (still `setInterval(…, 16)`, about 60 polls per second, which meets 2.5). It uses `createEdgeDetector` per pad and `mapGamepadButton(index, gp.mapping, !!activeFocusSource)`. It also publishes the connect state.
- `window.onNativeKey(code, true)` uses `mapAndroidKey`.
- DOM `keydown` keeps its existing key shortcuts, mapped through the same function.
- Cardboard remote: in VR_Mode a screen `touchstart` / `click` is a Select press at the reticle, not a touch at the screen point (the Cardboard button taps a fixed screen position that has no relation to the gaze point). `onScreenTap` calls `onControllerPress('select', 'cardboard')` when `isInVRMode()`. Outside VR_Mode touch keeps its current raycast-at-finger behavior.

Select target resolution inside `triggerVRClick()` stays: laser controllers, then the gaze cursor, then the D-pad selected HUD button (`selectedVRButtonIndex >= 0`). The D-pad selection counts as an explicit target. When none of the three exists, nothing is dispatched (2.2).

**Fix for D7.** `executeVRClickOnElement` must run an action exactly once:

- If the element (or an ancestor) has the `vr-btn-click` component, do only `btnEl.emit('click')`. The component's `doAction` runs the action (it already has a 350 ms guard).
- Otherwise (`#screen-board`, `#wb-plane`, `#focus-exit-btn`), call the action function directly and do not emit.
- Remove the extra `btnEl.click()`. It also bubbles a DOM click to the `window` `click` listener (`onScreenTap`).

Because the Gamepad API and the native key path can both report one physical press, the 120 ms `actionGate` is a safety net. Whether the Gamepad API still delivers events when `dispatchKeyEvent` consumes the key could not be determined from the code. The gate makes the answer irrelevant.

Connect / disconnect (2.4): `gamepadconnected` and `gamepaddisconnected` listeners update `activeController` immediately and call `showNotice('Controller connected: ' + id, 3000)`. A polling fallback compares `getGamepads()` to the last known set on each poll.

#### Menu and help overlay (3.3, 3.8)

The repo has no menu. The design defines **the menu as the controller help overlay**: a DOM panel `#vr-help-overlay` and a camera-locked VR panel `#vr-help-panel` (canvas texture, so it shows in each stereo eye). Both show text built by `renderHelp(CONTROLLER_MAPPING)`. `toggleMenu()` flips an `isMenuOpen` boolean and shows or hides both panels. Escape / Back also closes it. 6DoF `laser-controls` entities and their `setupControllerListeners` wiring are not modified (3.9).

#### Web copy (`student.html`)

`student.html` has no HUD console, gamepad polling or native key forwarding. It receives the `controller` block, the poll loop, and a help overlay. Its actions map to what exists there: `mic` → `toggleMute()`, `hand` → `raiseHand()` (the existing handler name, kept per 8.2), `menu` → help overlay. `select` dispatches a click on the A-Frame cursor's `intersectedEl` if there is one. Focus and console actions are skipped where the target elements do not exist.

### 3. Teacher mute lock (Requirement 4)

#### Data

Participant node `sessions/{room}/participants/{uid}` (unchanged path):

- `isMuted` (bool): the student's microphone is off.
- `mutedByTeacher` (bool): the Teacher_Mute_Lock. Only a teacher action changes it after the join.
- `muteNoticeAt` (number): kept as is.

#### Teacher writes (4.1, 4.2, 4.7, 4.8)

One multi-path update per action, so `isMuted` and `mutedByTeacher` never disagree:

```js
// <vr-class-fixes:mute-writes>
function buildMuteUpdates(roomCode, uids, muted, nowMs) {
  var base = 'sessions/' + roomCode;
  var u = {};
  uids.forEach(function (uid) {
    var p = base + '/participants/' + uid;
    u[p + '/isMuted'] = muted;
    u[p + '/mutedByTeacher'] = muted;
    if (muted) {
      u[p + '/muteNoticeAt'] = nowMs;
    } else {
      u[p + '/unmutedByTeacher'] = true;   // kept for existing readers
      u[p + '/raisedHand'] = false;        // 5.6
      u[p + '/raisedHandAt'] = null;
    }
  });
  return u;
}
function buildMuteAllUpdates(roomCode, studentUids, muted, nowMs) {
  var u = buildMuteUpdates(roomCode, studentUids, muted, nowMs);
  u['sessions/' + roomCode + '/isMuted'] = muted;       // Session_Mute_Flag
  return u;
}
function buildLowerHandUpdates(roomCode, uid) {          // 5.7
  var u = {};
  u['sessions/' + roomCode + '/participants/' + uid + '/raisedHand'] = false;
  u['sessions/' + roomCode + '/participants/' + uid + '/raisedHandAt'] = null;
  return u;
}
// </vr-class-fixes:mute-writes>
```

Callers:

- Android bridge (`TeacherSessionActivity.WebAppInterface`): `muteStudent`, `unmuteStudent`, `muteAll`, `unmuteAll`, and the new `lowerHand`. `muteAll` / `unmuteAll` read `participants` once with `get()`, skip entries that have `status == "left"`, build the same map (Java twin `MuteWrites`), and call `updateChildren`.
- `teacher_dashboard.html`: `muteStudent`, `muteAllStudents` and the new unmute-all call `window.AndroidBridge.*` when present (D6) and the shared builder otherwise.
- `classroom.html`, `dashboard.html`, `index.html`: use the builder.

Mute all also affects students who join later: see "Join" below.

#### Student side (4.3 to 4.6, 4.9 to 4.12)

Native (`StudentSessionActivity`):

- The participant listener computes `locked = mutedByTeacher == true` and calls `webView.evaluateJavascript("setTeacherMuteLock(" + locked + ")")` on every change. It no longer writes `mutedByTeacher=false` (fixes D1). It keeps a `volatile boolean teacherMuteLocked` and the last known value if the listener errors (4.12). The Firebase SDK re-delivers the node when the connection returns.
- `setMuteState(false)` and `toggleMute()` ignore the request while `teacherMuteLocked`, and re-send `setTeacherMuteLock(true)` so the page corrects itself.
- The session-level `isMuted` listener only matters for people joining later (see Join). It stops calling `forceMute()` and showing a toast on unrelated session field changes (fixes D4).

Page (`vr_classroom.html`, `student.html`):

```js
// <vr-class-fixes:mic-lock>
// state: { micOn: bool, locked: true | false | null (null = not known yet) }
function micReducer(state, event) {
  switch (event.type) {
    case 'lock':   return { micOn: false, locked: true };
    case 'unlock': return { micOn: false, locked: false };            // 4.9: mic stays off
    case 'toggle':
      if (state.locked !== false) return state;                        // locked or unknown: refuse
      return { micOn: !state.micOn, locked: false };
    default:       return state;
  }
}
function micToggleNotice(state) {
  if (state.locked === true)  return { text: 'Muted by teacher', ms: 3000 };   // 3.5, 4.11
  if (state.locked === null)  return { text: 'Checking mute status…', ms: 3000 };
  return null;
}
function micViewModel(state) {
  return { disabled: state.locked !== false, lockedIndicator: state.locked === true };
}
// </vr-class-fixes:mic-lock>
```

- `toggleMute()` is the only function that turns the mic on. It applies `micReducer`, shows `micToggleNotice` when the state refused the request, and only then calls Jitsi and the bridge. Every entry point already ends in it: HUD button, 3D console, gaze select, gamepad, native key, keyboard. `updateMuteState(m)` and `forceMute()` also go through the reducer, so an external caller cannot unmute a locked student.
- `setTeacherMuteLock(locked)` dispatches `lock` / `unlock`. A lock mutes the Jitsi track immediately (4.3).
- Initial state is `{ micOn: false, locked: null }`. The mic starts off (`isMuted = true` already) and the first participant snapshot, forwarded by native right after `onPageFinished`, sets `locked`. This also covers a rejoin (4.10).
- The DOM `btn-mic` keeps its `onclick="toggleMute()"` and gets `aria-disabled="true"` plus a `locked` class with a lock icon while `micViewModel.disabled`. It does not use the `disabled` attribute, because a disabled button would not fire a click and the student would not see "Muted by teacher" (4.4 and 4.11 together). `renderMicCanvas()` draws a lock and the label `LOCKED` on the 3D console button.
- `showNotice(text, ms)` is new: a DOM line plus the HUD label on the 3D console so it appears in stereo mode too.

#### Join (4.10)

Both join paths currently replace the node with `setValue(participantData)`. They change to build the data with the existing node and the session flag:

```js
// <vr-class-fixes:join-data>
function buildJoinData(existingNode, sessionMuted, base) {
  var keepLock = !!(existingNode && existingNode.mutedByTeacher === true) || sessionMuted === true;
  var d = Object.assign({}, base);                 // displayName, avatar..., status, timestamps
  d.isMuted = keepLock;
  d.mutedByTeacher = keepLock;
  d.raisedHand = false;                            // fresh join
  d.raisedHandAt = null;
  d.inVR = false;                                  // 6.5
  return d;
}
// </vr-class-fixes:join-data>
```

Java twin: `MuteLock.initialFor(DataSnapshot existing, Boolean sessionMuted)`. `JoinSessionActivity` already has the participants snapshot. `StudentHomeActivity.autoJoinAsParticipant` adds a `get()` of the participant node first and stops hard-coding `mutedByTeacher=false`.

#### Teacher indicator (4.13)

`renderStudentRow` in every roster shows the muted indicator when `mutedByTeacher === true`. The native payload in `TeacherSessionActivity` gains `mutedByTeacher`. `classroom.html` already shows a "Muted" tag from `isMuted`; it switches to `mutedByTeacher`. `teacher_dashboard.html` and `dashboard.html` / `index.html` add a muted icon next to the name.

#### Limits

The lock is enforced by the clients, plus the native guard. A modified client with a valid login could still write `mutedByTeacher=false` into its own node because the database rules give a student write access to the whole node. A rule would close this: a `.validate` on `participants/$uid/mutedByTeacher` that accepts a change only when the writer is the session teacher. A draft rule needs emulator tests and has an interaction with the first-join write, so it is listed under Open Questions and not in the baseline.

### 4. Raise hand (Requirement 5)

Student:

- `toggleHand()` (page) computes `next = !handRaised`, updates the UI, and calls `AndroidBridge.setHandRaised(next)`. The old toggle method `raiseHand()` stays as a shim for old pages but no new code calls it. This removes D8.
- `StudentSessionActivity.setHandRaised(boolean raised)` writes `raisedHand` and `raisedHandAt` (`ServerValue.TIMESTAMP` when raised, `null` when lowered) in one `updateChildren`. It keeps `isHandRaised` in sync with the value it wrote.
- `StudentHomeActivity`'s raise-hand button writes the same two fields.
- The Hand_Button stays enabled while locked (5.3). `micViewModel` has no effect on it.
- The participant listener forwards `raisedHand` to the page (`setHandState(bool)`) so the page follows a teacher unmute or a teacher lower-hand (5.6, 5.7).
- Leaving: `markStudentLeft` and the `onDisconnect` update add `raisedHand=false` and `raisedHandAt=null` (5.8).
- Web `student.html`: `raiseHand()` keeps its name and writes the same fields when it has a database connection.

Teacher rosters (`classroom.html`, `teacher_dashboard.html`, `dashboard.html`, `index.html`):

```js
// <vr-class-fixes:roster>
function rosterStatus(p) {                       // 6.6, 6.7, 6.8
  if (p && p.raisedHand === true) return { text: 'Has a Question', raised: true, vrBadge: p.inVR === true };
  return { text: (p && p.inVR === true) ? 'Active in VR' : 'Active', raised: false, vrBadge: false };
}

function sortRoster(list) {                      // 5.9, stable
  var withIdx = list.map(function (p, i) { return { p: p, i: i }; });
  withIdx.sort(function (a, b) {
    var ar = a.p.raisedHand === true, br = b.p.raisedHand === true;
    if (ar !== br) return ar ? -1 : 1;
    if (ar && br) {
      var d = (a.p.raisedHandAt || 0) - (b.p.raisedHandAt || 0);
      if (d !== 0) return d;
    }
    return a.i - b.i;
  });
  return withIdx.map(function (x) { return x.p; });
}

// prevRaised: { uid: bool }. Returns the uids whose hand just went up. First call seeds and returns [].
function risingHands(prevRaised, list, isFirst) {
  var rising = [];
  list.forEach(function (p) {
    if (!isFirst && p.raisedHand === true && prevRaised[p.id] !== true) rising.push(p.id);
    prevRaised[p.id] = p.raisedHand === true;
  });
  return rising;
}
// </vr-class-fixes:roster>
```

- `syncStudents` calls `sortRoster`, renders `rosterStatus`, and calls `playRaiseAlert()` once per uid returned by `risingHands`. The alert is a short WebAudio tone plus a CSS highlight on the card. It does not need a sound file.
- The first snapshot seeds `prevRaised` so a teacher who opens the page while hands are already up does not get a burst of alerts. This is an interpretation of 5.5 ("becomes true"); see Open Questions.
- New actions: a "Lower hand" control on each raised student (`classroom.html` student modal, `teacher_dashboard.html` card). Android: `AndroidBridge.lowerHand(uid)`. Web: `db.ref().update(buildLowerHandUpdates(...))`.
- `TeacherSessionActivity` JSON payload adds `raisedHandAt`, `inVR`, `mutedByTeacher`, `jitsiId`.
- `teacher_dashboard.html` replaces "✋ Hand Raised" with "Has a Question".

### 5. "Active in VR" (Requirement 6)

Write path: new `inVR` boolean in the participant node.

- Page: `isInVRMode()` is `isStereoMode || (scene.is && scene.is('vr-mode'))` (the expression the file already repeats). `syncVRPresence()` reads it and, only if the value changed, calls `AndroidBridge.setInVR(value)`. It is called at the end of `enableStereoscopicView`, `disableStereoscopicView`, from the `enter-vr` and `exit-vr` scene events, and from `beforeunload`.
- Native `StudentSessionActivity.setInVR(boolean v)`:

  ```java
  DatabaseReference ref = participantRef().child("inVR");
  ref.setValue(v);
  if (v) ref.onDisconnect().setValue(false); else ref.onDisconnect().cancel();   // 6.4
  ```

- Join paths write `inVR=false` (6.5). `markStudentLeft` and the existing `onDisconnect` update add `inVR=false` (6.3).
- Web `student.html`: same logic using `db.ref(...).update({ inVR })` and `onDisconnect().set(false)`. The page has no auth SDK (like D10), so this write is subject to the same limits as its existing presence writes. That limit is not changed here.

Read path: `rosterStatus` above is the single rule. Rosters affected: `classroom.html` (replaces the hard-coded "Active in VR"), `teacher_dashboard.html` (replaces "Attending"), `dashboard.html`, `index.html`. A raised hand with `inVR` shows a small headset badge next to "Has a Question". Display lag is bounded by the Firebase listener, which is well under 2 seconds on a normal connection (6.9, 5.4).

`TeacherDashboardActivity.java` (6.10): it shows the enrolled roster only (name and Remove button). It has no live status text, so there is nothing to change there. If you want a status line added to that screen, it would call a Java twin of `rosterStatus`; I did not add one because it would be new UI. See Open Questions.

### 6. Teacher flow and Jitsi moderator rights (Requirement 7)

#### State machine

```mermaid
stateDiagram-v2
  [*] --> APP_START
  APP_START --> WEB_LOGIN: no valid session
  APP_START --> JITSI_LOGIN: valid session (7.12)
  WEB_LOGIN --> JITSI_LOGIN: webOk (within 2 s)
  WEB_LOGIN --> WEB_LOGIN_FAILED: webFail(reason)
  WEB_LOGIN_FAILED --> WEB_LOGIN: retryWeb (7.7)
  JITSI_LOGIN --> ROOM_JOINED: videoConferenceJoined
  JITSI_LOGIN --> JITSI_FAILED: jitsiFail(reason)
  JITSI_LOGIN --> JITSI_TIMEOUT: 30 s without join (7.9)
  JITSI_FAILED --> JITSI_LOGIN: retryJitsi (7.8, never WEB_LOGIN)
  JITSI_TIMEOUT --> JITSI_LOGIN: retryJitsi
  ROOM_JOINED --> MODERATOR_CONFIRMED: participantRoleChanged(role=moderator)
  ROOM_JOINED --> NO_MODERATOR: no moderator event in 5 s (7.10)
  NO_MODERATOR --> JITSI_LOGIN: retryJitsi
  MODERATOR_CONFIRMED --> ENDED: endClass
  ENDED --> [*]
```

```js
// <vr-class-fixes:teacher-flow>
var FLOW_TRANSITIONS = {
  APP_START:           { noSession: 'WEB_LOGIN', validSession: 'JITSI_LOGIN' },
  WEB_LOGIN:           { webOk: 'JITSI_LOGIN', webFail: 'WEB_LOGIN_FAILED' },
  WEB_LOGIN_FAILED:    { retryWeb: 'WEB_LOGIN' },
  JITSI_LOGIN:         { joined: 'ROOM_JOINED', jitsiFail: 'JITSI_FAILED', timeout: 'JITSI_TIMEOUT' },
  JITSI_FAILED:        { retryJitsi: 'JITSI_LOGIN' },
  JITSI_TIMEOUT:       { retryJitsi: 'JITSI_LOGIN' },
  ROOM_JOINED:         { moderator: 'MODERATOR_CONFIRMED', noModerator: 'NO_MODERATOR' },
  NO_MODERATOR:        { retryJitsi: 'JITSI_LOGIN' },
  MODERATOR_CONFIRMED: { endClass: 'ENDED' },
  ENDED:               {}
};

// Pure: returns { state, log } where log is null for ignored events (background / foreground, unknown events).
function flowStep(state, eventName, nowMs, detail) {
  var next = FLOW_TRANSITIONS[state] && FLOW_TRANSITIONS[state][eventName];
  if (!next) return { state: state, log: null };
  return { state: next, log: { at: nowMs, from: state, event: eventName, to: next, outcome: detail || 'ok' } };
}
function actionsEnabled(state) { return state === 'MODERATOR_CONFIRMED'; }   // 7.5, 7.10
// </vr-class-fixes:teacher-flow>
```

`background` and `foreground` are not transitions. The state is stored outside the page and restored at start, so a resume lands in the same state without repeating a login (7.11).

#### Moderator detection and actions (7.4, 7.5, 7.6, 7.10)

- Domain stays `meet.jit.si`. The students' `lib-jitsi-meet` connection is configured for that domain, and a switch to JaaS (`8x8.vc`) would need a token for every student. Not changed.
- `initJitsiMeetScreen` registers, before the join completes, the IFrame API events `videoConferenceJoined` (gives the local participant `id`), `participantRoleChanged` (moderator confirmation: `role === 'moderator'` for the local id), and the failure events. Exact event names and payloads must be checked against the `external_api.js` version in use; the public docs list `participantRoleChanged` and the commands `muteRemoteParticipant`, `muteEveryone`, `kickParticipant` and `grantModerator` ([Jitsi IFrame commands](https://jitsi.github.io/handbook/docs/dev-guide/dev-guide-iframe-commands/)).
- After `joined`, a 5 second timer starts. If no moderator event arrives, the flow goes to `NO_MODERATOR`: the page shows "Moderator rights not granted" and disables the mute, kick and end-class controls (`actionsEnabled`).
- With rights confirmed, the controls call Jitsi in addition to the Firebase flags they write today:
  - mute participant: `executeCommand('muteRemoteParticipant', jitsiId)`
  - kick participant: `executeCommand('kickParticipant', jitsiId)`
  - end class: kick every other participant, then `hangup`, then the existing `status = closed` write (`AndroidBridge.endClass()` on Android).
- `jitsiId` mapping: students publish `participants/{uid}/jitsiId` once `CONFERENCE_JOINED` fires, with `jitsiRoom.myUserId()` from `lib-jitsi-meet`. In the iframe API that same string is the participant id. Android: `AndroidBridge.setJitsiId(String)` writes it; web `student.html` writes it directly. If `jitsiId` is missing for a student, the Firebase flags still apply and the Jitsi call is skipped.
- Teachers who open the room second may not become moderator on a public room if a student arrived first. This is the case `NO_MODERATOR` and "retry" cover. I cannot tell from the code whether `meet.jit.si` currently shows a host sign-in prompt. The design treats "Jitsi_Login" as whatever the Jitsi page does until `videoConferenceJoined`, with the 30 second timeout around it.

#### Web login, lifecycle, and logging (7.1 to 7.3, 7.7, 7.11 to 7.13)

- Android: `WEB_LOGIN` completes at `APP_START` because `window.AndroidBridge` exists and native Firebase sign-in already ran (`noSession` is never emitted; `validSession` is). Browser: `WEB_LOGIN` is the existing overlay and `auth.onAuthStateChanged` emits `webOk` / `webFail`, with the failure reason shown in the existing `#login-error` banner (7.7).
- `webOk` triggers `startJitsi()` in the same tick (7.3).
- Persistence: `TeacherSessionActivity` gets `android:configChanges="keyboardHidden|orientation|screenSize|screenLayout|smallestScreenSize"` like `StudentSessionActivity`, so rotation no longer reloads the WebView. The page stores the flow state per room code through `AndroidBridge.saveFlowState(json)` / `getFlowState()` (SharedPreferences), and restores it on load. On the web, `sessionStorage` does the same job.
- Logging (7.13): each non-null `flowStep().log` is appended to an in-page list, sent to `AndroidBridge.logFlow(json)` (which calls `Log.i("TEACHER_FLOW", …)`), and printed to the console. `TeacherSessionActivity`'s `WebChromeClient` gains `onConsoleMessage` so page logs reach logcat.
- Jitsi timeout: `startJitsi()` arms a 30 second timer cleared by `joined`; it emits `timeout` (7.9).

#### Token_Server (7.14)

The clause only applies where the Token_Server issues Jitsi credentials. It does not. `AgoraTokenServer/server.js` is not changed. If the JaaS token signing is later moved to the server (the fix for F5), the endpoint must verify the Firebase ID token, check `session.teacherId === uid`, and wrap its work in a 3 second race that returns a 504 JSON error on timeout.

### 7. Consistency across copies (Requirement 8)

- **Parity script** `scripts/check-parity.js` (Node, no dependencies):
  1. For each block name, extracts the text between markers in every file that must carry it and checks the texts are identical.
  2. Compares the set of `id="…"` and `onclick="…"` names in each modified HTML file with the git `HEAD` version and fails if any baseline name is missing (8.2).
  3. Checks that the three path templates still appear (8.3).
- **Which files carry which block**:

| Block | Files |
|---|---|
| `enrollment` | `dashboard.html`, `index.html`, `teacher_dashboard.html` |
| `join-gate` | none in HTML (Java only); kept in the vectors for the Java test |
| `mute-writes`, `roster` | `classroom.html`, `teacher_dashboard.html`, `dashboard.html`, `index.html` |
| `controller`, `mic-lock`, `join-data` | `vr_classroom.html`, `student.html` |
| `teacher-flow` | `teacher_dashboard.html`, `classroom.html` |

  `dashboard.html` and `index.html` showed the same content and line numbers in every region I inspected. Run `cmp` on them before editing; if they are identical, treat `index.html` as a copy.
- **Java twins**: `StudentIdentifier`, `MuteWrites`, `MuteLock`. Each is tested against the same JSON vectors as its JS block (`vr-class-fixes-vectors.json`).
- The `join-gate` rule has no HTML twin because only Android joins as a class member today.

## Data Models

### `sessions/{room}/participants/{uid}`

| Field | Type | Written by | Notes |
|---|---|---|---|
| `displayName`, `avatarId`, `avatarUrl` | string | student join | unchanged |
| `isMuted` | bool | student (mic state), teacher (mute) | unchanged |
| `mutedByTeacher` | bool | join (preserved), teacher | the Teacher_Mute_Lock; students do not clear it |
| `muteNoticeAt`, `unmutedByTeacher`, `studentMuted` | number / bool | teacher / legacy | unchanged |
| `raisedHand` | bool | student, teacher (lower, unmute), leave | unchanged name |
| `raisedHandAt` | number or null | student (server timestamp), teacher | **new**, for ordering |
| `inVR` | bool | student | **new** |
| `jitsiId` | string | student | **new**, for Jitsi mute / kick |
| `status`, `leftAt`, `lastSeen`, `lastSeenAt`, `joinedAt`, `kicked`, `kickedAt` | various | unchanged | unchanged |

### `users/{uid}`

Adds `universityIdKey` (string, lowercase of `universityId`). `universityId` keeps its name and meaning.

### Database rules

`users/.indexOn`: `["email", "universityIdKey", "universityId"]`. No other change in the baseline. Paths in Requirement 8.3 are unchanged.

### Strings

| Key | New text |
|---|---|
| `error_student_not_found` | `No student found for %1$s` |
| `error_already_enrolled` | `Student already enrolled` |
| `error_class_access_denied` | `You are not enrolled in this class` |
| `dialog_enroll_student_hint` | `Student email or ID / roll number` |

## Error Handling

| Situation | Behavior |
|---|---|
| Enrollment identifier empty or illegal (1.8) | Validation message, no query |
| Database query fails | Existing `error_db` toast; the in-flight flag is cleared; no write |
| No / several students match (1.6, 1.7) | Messages above, no write |
| Enrollment transaction aborts (already enrolled) | "Student already enrolled", record unchanged, index entry re-written |
| Join without enrollment record | "You are not enrolled in this class", no participant write |
| Student presses mic while locked or lock unknown | Mic stays off; notice "Muted by teacher" or "Checking mute status…" for 3 s |
| Participant listener error | Keep the last known lock; the SDK re-delivers on reconnect (4.12) |
| `getGamepads()` unavailable or returns null entries | Skip the pad; no exception |
| Gamepad disconnects while a button is held | The edge detector state for that pad is dropped; no stuck press |
| Web login failure | Reason shown in `#login-error`; Web_Login stays available (7.7) |
| Jitsi failure or 30 s timeout | Reason or timeout text with a "Retry Jitsi" action that never re-enters Web_Login (7.8, 7.9) |
| No moderator event within 5 s of joining | "Moderator rights not granted"; mute, kick and end-class disabled (7.10) |
| Student has no `jitsiId` | Firebase flags still applied; Jitsi command skipped |
| Teacher activity recreated or app backgrounded | Flow state restored from storage; no completed login repeated (7.11) |

## Correctness Properties

*A property is a characteristic or behavior that should hold true across all valid executions of a system-essentially, a formal statement about what the system should do. Properties serve as the bridge between human-readable specifications and machine-verifiable correctness guarantees.*

Property reflection: the prework produced about 55 testable criteria. Criteria 1.2, 1.3 and 1.1 fold into one classification property. 1.6 and 1.7 fold into the resolver property with 1.4. 2.1, 2.2 and 2.6 share an edge-and-target property. 3.1, 3.6 and 3.7 fold into one mapping property. 3.5, 4.5, 4.6 and 4.11 are all views of one lock invariant over event sequences. 4.4 and 4.9 share the view-model and unlock property. 4.1, 4.2, 4.7, 4.8 and 5.6 share the update-builder property. 6.1 to 6.3 are one presence model. 6.6, 6.7, 6.8 and 6.10 are one status rule. 7.7, 7.8, 7.10, 7.11 and 7.13 are one state machine property. Timing criteria (2.4, 2.5, 4.3, 4.11 duration, 6.9, 7.3, 7.9) and live-server criteria (6.4, 7.4, 7.14) are example or integration tests, not properties.

### Property 1: Identifier classification and routing

For any string, `classifyIdentifier` returns exactly one of `email`, `studentId`, or `invalid`. A string whose trimmed form contains `@` and passes the email check is `email` with field `email`. A string without `@` made only of letters, digits and hyphens (with at least one letter or digit) is `studentId` with field `universityIdKey`. Every other string, including empty and whitespace-only, is `invalid` and causes no lookup.

**Validates: Requirements 1.1, 1.2, 1.3, 1.8**

### Property 2: Identifier normalization ignores case and surrounding whitespace

For any identifier and any user set, padding the identifier with whitespace and changing the case of its letters does not change the classification, the normalized value, or the resolved uid; and `normalizeIdentifier(normalizeIdentifier(x))` equals `normalizeIdentifier(x)`.

**Validates: Requirements 1.5**

### Property 3: Resolution depends only on the count of matching students

For any set of user records and any identifier, `resolveStudent` returns `one` with that uid when exactly one distinct student matches, `none` when no student matches (non-student accounts never count), and `many` when more than one distinct student matches. Only the `one` outcome produces an enrollment write map, and that map contains exactly `classes/{classId}/enrolledStudents/{uid}` and `enrollments/{uid}/{classId}`.

**Validates: Requirements 1.4, 1.6, 1.7**

### Property 4: Enrollment is idempotent

For any student and class, enrolling the same student a second time (or concurrently) leaves exactly one enrollment record with the original `enrolledAt`, reports "already enrolled", and leaves both database entries present.

**Validates: Requirements 1.4, 1.9**

### Property 5: A stored student ID can be found again

For any valid student ID, the profile created at registration has `universityId` equal to the typed ID and `universityIdKey` equal to its normalized form, and a lookup by that ID in any letter case with any surrounding whitespace resolves to that student's uid.

**Validates: Requirements 1.10**

### Property 6: The join gate matches the enrollment table

For any enrollment table, session and student uid where the session names a class, `canJoin` is true if and only if `classes/{classId}/enrolledStudents/{uid}` exists. When it is false, no participant node is written.

**Validates: Requirements 1.11, 1.12**

### Property 7: One click per press, only when something is targeted

For any sequence of pressed / not-pressed samples for a select input, the number of select presses equals the number of rising edges, holding the button adds none. For any scene target state, each press dispatches exactly one click to the first target by priority (laser, gaze, D-pad selection) when one exists, and no click when none exists.

**Validates: Requirements 2.1, 2.2, 2.6**

### Property 8: One action per physical press across input sources

For any set of events from the Gamepad API, native key, DOM key and Cardboard sources that represent one physical press and arrive within the gate window, `onControllerPress` runs the action exactly once; every select-type source event (gamepad index 0, key codes for select, Cardboard touch or click in VR mode) normalizes to `select`.

**Validates: Requirements 2.3, 2.6**

### Property 9: Mapping table is single-valued and respects the gamepad layout

For any button index and any `gamepad.mapping` value, `mapGamepadButton` returns at most one action. For `standard` it equals the table entry for that index (or none if absent). For any other mapping it returns `select` for index 0 and no action for every other index.

**Validates: Requirements 3.1, 3.6, 3.7**

### Property 10: Controller input equals the on-screen button

For any starting mic, lock and hand state, the mic action from the controller and a click on the Mic_Button leave the same final state and make the same bridge calls; likewise for the hand action and the Hand_Button.

**Validates: Requirements 3.2, 3.4**

### Property 11: Menu toggle is an involution

For any initial menu state, one menu press flips it and two presses restore it.

**Validates: Requirements 3.3**

### Property 12: The help overlay lists every mapping entry

For any mapping table, the generated help text contains the action label and the button label of every entry.

**Validates: Requirements 3.8**

### Property 13: The mute lock holds against every input

For any sequence of events made of mic toggle requests (from any source), lock events, unlock events and rejoin events, whenever the last lock-related event is `lock` or the lock is unknown, the mic is off after every step and no toggle request turns it on; no student-originated write in the sequence sets `mutedByTeacher` to false; a refused toggle yields the notice "Muted by teacher" (or the checking notice when unknown).

**Validates: Requirements 3.5, 4.3, 4.5, 4.6, 4.11**

### Property 14: Unlocking leaves the mic off and enables the control

For any state, applying `unlock` produces `locked = false`, `micOn = false`, and a view model with the Mic_Button enabled; for any state with `locked = true`, the view model shows the button disabled with the locked indicator, and the Hand_Button is never disabled by the lock.

**Validates: Requirements 4.4, 4.9, 5.3**

### Property 15: Mute update maps touch exactly the right fields

For any room, set of student uids and boolean, the map from `buildMuteUpdates` sets `isMuted` and `mutedByTeacher` to the boolean for each listed uid and writes nothing under any other uid. `buildMuteAllUpdates` additionally sets `sessions/{room}/isMuted` to the boolean. Unmuting (`false`) also sets `raisedHand` to false and `raisedHandAt` to null for each uid. Muting then unmuting the same uid ends with `isMuted` and `mutedByTeacher` both false.

**Validates: Requirements 4.1, 4.2, 4.7, 4.8, 5.6**

### Property 16: Joining preserves the lock and resets presence fields

For any existing participant node (or none), any session mute flag and any base join data, `buildJoinData` sets `isMuted` and `mutedByTeacher` to true if the existing node has `mutedByTeacher` true or the session flag is true, and to false otherwise; and always sets `raisedHand` false and `inVR` false.

**Validates: Requirements 4.10, 6.5**

### Property 17: Roster rows show the muted and raised-hand indicators

For any participant list, a rendered row contains the muted indicator if and only if `mutedByTeacher` is true, and contains the raised-hand indicator and the text "Has a Question" if and only if `raisedHand` is true.

**Validates: Requirements 4.13, 5.4**

### Property 18: Raising and lowering the hand always agree with what is written

For any initial hand state and any lock state, activating the Hand_Button sets the local state to its negation and the recorded database write carries that same value; activating it twice restores the original state.

**Validates: Requirements 5.1, 5.2**

### Property 19: The raise alert fires once per rising edge

For any sequence of roster snapshots, the number of alerts for a student equals the number of false-to-true transitions of that student's `raisedHand` after the first snapshot, and no alert fires while the value stays true.

**Validates: Requirements 5.5**

### Property 20: Lower-hand and leave updates clear the hand

For any uid, `buildLowerHandUpdates` sets `raisedHand` false and `raisedHandAt` null for that uid only; for any session state, the leave update and the disconnect update both set `raisedHand` false and `inVR` false.

**Validates: Requirements 5.7, 5.8**

### Property 21: Roster order puts raised hands first, oldest first

For any participant list, `sortRoster` returns a permutation of the input in which every student with a raised hand comes before every student without one, raised students are in ascending `raisedHandAt`, and students without a raised hand keep their relative order.

**Validates: Requirements 5.9**

### Property 22: The VR flag follows the VR state

For any sequence of events from {join, enter VR, exit VR, leave, disconnect}, after each step `inVR` is true if and only if the student has joined, has not left or disconnected, and the last VR event was enter VR; it is false immediately after join.

**Validates: Requirements 6.1, 6.2, 6.3**

### Property 23: One status rule everywhere

For any participant, `rosterStatus` returns "Has a Question" when `raisedHand` is true (with the VR badge if and only if `inVR` is true), "Active in VR" when `raisedHand` is false and `inVR` is true, and "Active" otherwise; and the function in every copy returns identical results for identical input.

**Validates: Requirements 6.6, 6.7, 6.8, 6.10**

### Property 24: The teacher flow state machine respects its rules

For any sequence of flow events, including background and foreground events inserted at any point: a `retryJitsi` event never produces `WEB_LOGIN`; no completed login step is entered again unless a failure or retry event caused it; background and foreground events leave the state unchanged; `actionsEnabled` is true if and only if the state is `MODERATOR_CONFIRMED`; failure states always offer their retry event; and each accepted transition yields exactly one log record with a numeric timestamp, the from and to states, and an outcome.

**Validates: Requirements 7.5, 7.7, 7.8, 7.10, 7.11, 7.13**

### Property 25: Ending the class closes the session and removes everyone

For any participant list, the end-class plan sets the session status to ended (or closed, as the existing code writes) and lists a kick for every participant other than the teacher that has a `jitsiId`.

**Validates: Requirements 7.6**

### Property 26: Web and Android copies produce identical writes

For any generated user action and state, every update-map builder (`buildEnrollmentWrites`, `buildMuteUpdates`, `buildMuteAllUpdates`, `buildLowerHandUpdates`, `buildJoinData`) in each HTML copy and in its Java twin returns deeply equal output; and `classifyIdentifier`, `resolveStudent`, `rosterStatus` and `sortRoster` return equal results.

**Validates: Requirements 8.4**

## Testing Strategy

### Dual approach

- **Property tests** cover Properties 1 to 26 on the pure functions. Minimum 100 iterations each. Each test carries the tag `Feature: vr-class-fixes, Property N: <property text>`.
- **Example / edge tests** cover the criteria that are not properties.
- **Integration tests** cover live-server and timing criteria.

### Tooling

- **JS blocks:** [fast-check](https://fast-check.dev/) with Node's built-in `node:test`, in a new `Teacher-Web-Dashboard/tests/` folder with its own `package.json` (the repo has no JS test setup). A helper reads an HTML file, extracts the text between the block markers, and evaluates it in a `vm` context, so the tests run the shipped code with no refactor into modules. The helper is also the base of the parity script.
- **Java twins:** JUnit 4 (already used). To avoid a JUnit 5 migration (the project uses Robolectric, which is JUnit 4), property tests are plain JUnit 4 tests with a seeded `java.util.Random` and at least 100 generated cases, logging the seed on failure. If you prefer a property library, jqwik works with the vintage engine but needs Gradle `useJUnitPlatform()`.
- **Shared vectors:** `vr-class-fixes-vectors.json` holds generated-and-pinned inputs with expected outputs. Both languages read it (Property 26).

### Unit and example tests

| Area | Tests |
|---|---|
| Messages | `No student found for X`, `Student already enrolled`, `You are not enrolled in this class`, `Muted by teacher`, `Moderator rights not granted` (exact strings) |
| 2.4 | Fake clock; synthetic `gamepadconnected` / `gamepaddisconnected`; notice shows for 3000 ms |
| 3.9 | The `laserControls`, `leftHand`, `rightHand` entities and `setupControllerListeners` are unchanged from baseline |
| 4.3, 4.11 | Fake clock; lock event turns the mic off; refused toggle notice lasts 3000 ms |
| 4.12 | Fake database emits an error then a value; the lock is kept during the error |
| 7.1, 7.3, 7.9, 7.12 | Transition table has both login states; `webOk` starts Jitsi in the same tick; 30 s timer; valid session starts at `JITSI_LOGIN` |
| 7.2 | Robolectric: `addJavascriptInterface` is called before `loadUrl` |
| 8.1 to 8.3 | `scripts/check-parity.js` |

### Integration tests (manual or emulator)

- Two-client Firebase emulator runs for 4.3 (mic off within 2 s), 5.4 and 6.9 (roster within 2 s), 6.4 (`onDisconnect` clears `inVR` when the connection drops).
- Device check for 2.5: count `pollGamepad` calls over one second in VR mode, expect at least 30.
- Staging check against `meet.jit.si` for 7.4: the teacher joins first and gets `participantRoleChanged` with `moderator`; a second case where a student joins first, expecting `NO_MODERATOR`.
- Device check for D7: one A press on the Mic_Button changes the mic state once.
- 7.14: not applicable unless the Token_Server issues Jitsi tokens.

## Open Questions and Assumptions

1. **Menu.** No menu exists. I defined it as the controller help overlay, toggled by Start (index 9 / key 108). That moves Start off "recenter" (Select still recenters). Say if you want a different button or a different menu.
2. **Sessions without a class.** `saveRoomCode` sets `classId` only when one is given, and the current join check lets a session without `classId` through. Requirement 1.11 says a join needs an enrollment record. I kept the pass-through so ad-hoc sessions still work. If every session must have a class, say so and `canJoin` returns false for those sessions.
3. **Server-side enforcement.** Both the enrollment join gate and the mute lock are enforced by clients only. A rule-based backstop for each is described above but not in the baseline. Adding them needs emulator rule tests.
4. **"Web login" in the Android app.** In code, the Android teacher flow has only the native Firebase sign-in; the page hides its own sign-in overlay. If your QA flow includes a second, visible web sign-in inside the app, that step is not in the code I read.
5. **Jitsi login on `meet.jit.si`.** I cannot tell from the code whether the public instance currently asks the teacher to sign in as host. The design measures the outcome (joined, then moderator role event) instead of assuming how the role is granted. The only way to guarantee the role is JaaS tokens on `8x8.vc`, which needs a student-side change and a server-side token endpoint. The leaked key (F5) should be rotated before that is considered.
6. **`TeacherDashboardActivity.java` and 6.10.** The class has no live status line, so nothing changes there. Tell me if you want one added.
7. **First-snapshot alerts.** A teacher who opens the roster while hands are already raised gets no alert for those hands. If you want an alert for each existing raised hand on load, the first-snapshot seed in `risingHands` is the only line to change.
8. **Duplicate student IDs** are reported at enrollment (1.7) and not prevented at registration.
9. **`dashboard.html` vs `index.html`.** They looked identical in every region I read. If they are not, each needs its own edit.
10. **Web `student.html`.** It has no HUD console or controller code and its Firebase writes run without a signed-in user. It gets the shared blocks and the writes that exist there today; it does not gain new capabilities beyond the requirements.
