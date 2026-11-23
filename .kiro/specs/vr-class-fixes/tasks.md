# Implementation Plan: VR Class Fixes

## Overview

This plan implements the five fixes in `requirements.md` using the design in `design.md`. The code is plain Java (Android) and inline JavaScript in HTML files, so the plan keeps web and Android copies in step with marker blocks (`// <vr-class-fixes:NAME>` ... `// </vr-class-fixes:NAME>`), a parity script, and Java twins that read the same JSON test vectors.

Languages: JavaScript (inline in HTML, tested with Node `node:test` and fast-check) and Java (Android, tested with JUnit 4).

Baseline decisions for the design's open questions (all taken from the design's stated defaults):

- The menu is the controller help overlay, toggled by Start (gamepad index 9, key code 108). Select (index 8, key 109) keeps "recenter".
- Sessions without a `classId` stay joinable (`canJoin` returns true when no `classId`).
- No server-side rules backstop in the baseline. The backstop work is in Task 11 and is optional.
- `TeacherDashboardActivity.java` gets no roster status line (only its enrollment dialog changes).

Conventions used by every task:

- File paths are relative to the repository root. `ANDROID` = `Teacher-Student-Android-App/app/src/main`, `JAVA` = `ANDROID/java/com/vrclassroom/app`, `ASSETS` = `ANDROID/assets`, `WEB` = `Teacher-Web-Dashboard`, `JSTEST` = `Teacher-Web-Dashboard/tests`, `JTEST` = `Teacher-Student-Android-App/app/src/test/java/com/vrclassroom/app`.
- Test vectors are split by area into `JSTEST/vectors/{enrollment,mute-writes,join-data}.json`, with a byte-identical copy in `Teacher-Student-Android-App/app/src/test/resources/vectors/`. The parity script checks that the copies match. (This splits the single `vr-class-fixes-vectors.json` named in the design so that parallel tasks never write the same file.)
- Preserve every existing element `id` and `onclick` handler name, and keep the database paths `classes/{classId}/enrolledStudents/{uid}`, `enrollments/{uid}/{classId}` and `sessions/{room}/participants/{uid}` unchanged (Requirements 8.2, 8.3).
- Page / native contract used by Tasks 5 and 7: page functions `setTeacherMuteLock(bool)` and `setHandState(bool)` are called by native; native bridge methods `setHandRaised(boolean)`, `setInVR(boolean)` and `setJitsiId(String)` are called by the page.
- Before editing `WEB/dashboard.html` and `WEB/index.html`, compare them (`cmp`). If identical, edit one and copy to the other; if not, edit each separately.
- The JaaS private key found in the design (F5) is out of scope. Do not touch it.

## Tasks

- [ ] 1. Test and parity infrastructure
  - [ ] 1.1 Create the JavaScript test harness
    - Create `JSTEST/package.json` (devDependency `fast-check`, script `node --test`), and `JSTEST/helpers/blocks.js` exporting `extractBlock(file, name)` and `loadBlocks(files, names)` that read an HTML file, extract the text between the markers and evaluate it in a `node:vm` context
    - Create the empty directory `JSTEST/vectors/` (a `.gitkeep` file)
    - _Requirements: 8.1, 8.4_

  - [ ] 1.2 Create the Java test scaffolding
    - In `Teacher-Student-Android-App/app/build.gradle` add `testImplementation 'org.json:json:20231013'` if org.json is not already usable from unit tests (JUnit 4 and Robolectric are already present)
    - Create `JTEST/VectorLoader.java` that reads `vectors/<name>.json` from test resources
    - Create the directory `Teacher-Student-Android-App/app/src/test/resources/vectors/` (a `.gitkeep` file)
    - _Requirements: 8.4_

  - [ ] 1.3 Write the parity script `scripts/check-parity.js`
    - Node, no dependencies. Driven by a table of block name to file list: `enrollment` (`WEB/dashboard.html`, `WEB/index.html`, `ASSETS/teacher_dashboard.html`); `mute-writes` and `roster` (`WEB/classroom.html`, `ASSETS/teacher_dashboard.html`, `WEB/dashboard.html`, `WEB/index.html`); `controller`, `mic-lock`, `hand-state`, `vr-presence`, `join-data` (`ASSETS/vr_classroom.html`, `WEB/student.html`); `teacher-flow` (`ASSETS/teacher_dashboard.html`, `WEB/classroom.html`)
    - Check 1: the text of each block is byte-identical in every listed file that contains the markers, and fail when a listed file lacks a block that is required once the block has been added to any copy
    - Check 2: for each modified HTML file, every `id="..."` and `onclick="..."` name in the git `HEAD` version is still present
    - Check 3: the three path templates from Requirement 8.3 still appear in the files that contained them at `HEAD`
    - Check 4: each vector file in `JSTEST/vectors/` is byte-identical to its copy under `app/src/test/resources/vectors/`
    - Print a readable report and exit non-zero on any failure
    - _Requirements: 8.1, 8.2, 8.3, 8.4_

- [ ] 2. Enrollment by email or student ID (Requirement 1)
  - [ ] 2.1 Add database indexes
    - In `Teacher-Student-Android-App/database.rules.json` set `users/.indexOn` to `["email", "universityIdKey", "universityId"]`
    - Change no other rule
    - _Requirements: 1.3, 1.10, 8.3_

  - [ ] 2.2 Implement the enrollment block in the web copies
    - In `WEB/dashboard.html` and `WEB/index.html` add the `enrollment` block: `normalizeIdentifier`, `classifyIdentifier`, `resolveStudent`, `buildEnrollmentWrites`, and an `enrollTransactionUpdate(current, record)` function extracted unchanged from the existing transaction callback (so "already enrolled" and the preserved `enrolledAt` can be tested)
    - Change the enrollment input `enroll-student-email` from `type="email"` to `type="text"` (keep the id) and change its label to "Student email or ID / roll number"
    - Rewrite the enroll handler: classify, show a validation message and run no query for `invalid`, query `orderByChild('email')` or `orderByChild('universityIdKey')` per `field` (email also queries the lowercase form and merges by uid; student ID also queries legacy `universityId` with the trimmed and UPPERCASE forms and merges by uid), then `resolveStudent`
    - Messages: `No student found for <Student_Identifier>` for none (a teacher match counts as none), an ambiguity message "More than one student matches this ID. Use the student's email instead." for many, `Student already enrolled` when the transaction aborts on an existing record; always re-write `enrollments/{uid}/{classId}`; keep the `enrollInFlight` guard
    - Create `JSTEST/vectors/enrollment.json` and its copy in `Teacher-Student-Android-App/app/src/test/resources/vectors/enrollment.json` with pinned inputs and expected outputs for `classifyIdentifier`, `resolveStudent` and `buildEnrollmentWrites`
    - _Requirements: 1.1, 1.2, 1.3, 1.4, 1.5, 1.6, 1.7, 1.8, 1.9, 8.1, 8.2, 8.3_

  - [ ] 2.3 Apply the enrollment block to the Android teacher page
    - In `ASSETS/teacher_dashboard.html` add the identical `enrollment` block (copy the text from `WEB/dashboard.html`) and the same lookup flow and messages, if the page has an enrollment control; keep all element ids
    - _Requirements: 1.1, 1.2, 1.3, 1.4, 1.6, 1.7, 1.8, 1.9, 8.1, 8.2_

  - [ ] 2.4 Implement the Java enrollment twin and the Android enroll dialog
    - Create `JAVA/StudentIdentifier.java` with `classify(String raw)` (using `EmailValidator.isValidEmail` for the email check), `resolve(List<UserMatch>)`, `buildEnrollmentWrites(...)`, and `profileFields(String rawId)` returning `universityId` (as typed, trimmed) and `universityIdKey` (lowercase)
    - In `JAVA/TeacherDashboardActivity.java` change the enroll dialog `EditText` from email input type to plain text with the hint `dialog_enroll_student_hint`; run the same lookup flow as the web copy (email query with lowercase merge; student ID query on `universityIdKey` plus legacy `universityId` trimmed and UPPERCASE, merge by uid); keep the existing transaction and the `enrollments/{uid}/{classId}` re-write
    - In `ANDROID/res/values/strings.xml` set `error_student_not_found` to `No student found for %1$s`, `error_already_enrolled` to `Student already enrolled`, and `dialog_enroll_student_hint` to `Student email or ID / roll number`; add a validation message and the ambiguity message
    - Do not add a status line to this activity
    - _Requirements: 1.1, 1.2, 1.3, 1.4, 1.5, 1.6, 1.7, 1.8, 1.9, 6.10, 8.1_

  - [ ]* 2.5 Write property test for identifier classification
    - File: `JSTEST/prop01-identifier-classification.test.js`
    - **Property 1: Identifier classification and routing**
    - **Validates: Requirements 1.1, 1.2, 1.3, 1.8**

  - [ ]* 2.6 Write property test for identifier normalization
    - File: `JSTEST/prop02-identifier-normalization.test.js`
    - **Property 2: Identifier normalization ignores case and surrounding whitespace**
    - **Validates: Requirements 1.5**

  - [ ]* 2.7 Write property test for student resolution
    - File: `JSTEST/prop03-student-resolution.test.js`
    - **Property 3: Resolution depends only on the count of matching students**
    - **Validates: Requirements 1.4, 1.6, 1.7**

  - [ ]* 2.8 Write property test for enrollment idempotence
    - File: `JSTEST/prop04-enrollment-idempotent.test.js`, using `enrollTransactionUpdate` and an in-memory two-path store
    - **Property 4: Enrollment is idempotent**
    - **Validates: Requirements 1.4, 1.9**

  - [ ]* 2.9 Write JUnit tests for `StudentIdentifier`
    - File: `JTEST/StudentIdentifierTest.java`: seeded random cases (at least 100, seed logged on failure) and the `enrollment.json` vectors; exact message strings; `profileFields`
    - _Requirements: 1.1, 1.2, 1.3, 1.5, 1.6, 1.7, 1.8, 8.4_

  - [ ] 2.10 Store the student ID at account creation
    - In `JAVA/RegisterActivity.java`, `ANDROID/res/layout/activity_register.xml` and `strings.xml` add `tilStudentId` / `etStudentId`, visible only while the Student role is selected, validated with `StudentIdentifier` (letters, digits, hyphens, 1 to 64 characters); `saveUserToDatabase` writes `universityId` and `universityIdKey` from `StudentIdentifier.profileFields`
    - In `JAVA/ProfileEditActivity.java` `saveProfileData`, for student profiles validate with the same rule and also write `universityIdKey`; teacher profiles keep the free-text rule and write no key
    - _Requirements: 1.10, 1.1_

  - [ ]* 2.11 Write property test for stored student IDs
    - File: `JTEST/StoredStudentIdPropertyTest.java` (seeded random, at least 100 cases): a profile built with `profileFields` is found again by the same ID in any case with any surrounding whitespace
    - **Property 5: A stored student ID can be found again**
    - **Validates: Requirements 1.10**

  - [ ] 2.12 Implement the join gate
    - Create `JAVA/EnrollmentGate.java` with a pure `canJoin(String classId, Set<String> enrolledUids, String uid)` (true when `classId` is null or empty, otherwise true only if the uid is enrolled) and `check(classId, uid, callback)` that reads `classes/{classId}/enrolledStudents/{uid}`
    - Use it in `JAVA/StudentHomeActivity.java` (`verifyRoomAndJoin`) and call it in `JAVA/JoinSessionActivity.java` before any participant write; on denial write nothing and show `error_class_access_denied`, set to `You are not enrolled in this class` in `strings.xml`
    - In `StudentHomeActivity.loadStudentProfile` backfill `universityIdKey` (lowercase of `universityId`) when `universityId` is present and the key is missing
    - _Requirements: 1.11, 1.12, 1.10_

  - [ ]* 2.13 Write property test for the join gate
    - File: `JTEST/JoinGatePropertyTest.java` (seeded random, at least 100 cases), including that no participant write occurs on denial (use a recording stub)
    - **Property 6: The join gate matches the enrollment table**
    - **Validates: Requirements 1.11, 1.12**

- [ ] 3. Checkpoint - Ensure all tests pass
  - Ensure all tests pass, ask the user if questions arise.

- [ ] 4. Teacher-side mute writes, roster status and raise-hand display (Requirements 4.1, 4.2, 4.7, 4.8, 4.13, 5.4 to 5.9, 6.6 to 6.10)
  - [ ] 4.1 Implement the `mute-writes` and `roster` blocks in `classroom.html`
    - In `WEB/classroom.html` add `mute-writes` (`buildMuteUpdates`, `buildMuteAllUpdates`, `buildLowerHandUpdates`) and `roster` (`rosterStatus`, `sortRoster`, `risingHands`, and a pure `rosterRowModel(p)` returning the status text, the muted-indicator flag from `mutedByTeacher`, and the raised-hand flag)
    - Use one `db.ref().update(map)` for mute, unmute, mute all, unmute all and lower hand; mute all and unmute all skip participants with `status == "left"`
    - Render: status via `rosterStatus` (replaces the hard-coded "Active in VR"), muted indicator from `mutedByTeacher` (replaces `isMuted`), "Has a Question" with a headset badge when `inVR`, ordering via `sortRoster`, a "Lower hand" control, and `playRaiseAlert()` (WebAudio tone plus card highlight) once per uid from `risingHands`; seed `prevRaised` on the first snapshot
    - Create `JSTEST/vectors/mute-writes.json` and its copy under `app/src/test/resources/vectors/` with pinned inputs and outputs
    - _Requirements: 4.1, 4.2, 4.7, 4.8, 4.13, 5.4, 5.5, 5.6, 5.7, 5.9, 6.6, 6.7, 6.8, 6.9, 6.10, 8.1, 8.2_

  - [ ] 4.2 Apply the blocks to the web dashboards
    - In `WEB/dashboard.html` and `WEB/index.html` add the identical `mute-writes` and `roster` blocks and the same rendering, writes, lower-hand control and raise alert as 4.1
    - _Requirements: 4.1, 4.2, 4.7, 4.8, 4.13, 5.4, 5.5, 5.6, 5.7, 5.9, 6.6, 6.7, 6.8, 6.10, 8.1, 8.2_

  - [ ] 4.3 Apply the blocks to the Android teacher page
    - In `ASSETS/teacher_dashboard.html` add the identical `mute-writes` and `roster` blocks
    - `muteStudent`, `muteAllStudents`, a new unmute-all, a new unmute and the lower-hand control call `window.AndroidBridge.muteStudent / unmuteStudent / muteAll / unmuteAll / lowerHand` when the bridge exists and the shared builders otherwise (fixes D6)
    - Replace "Attending" with `rosterStatus` output and "✋ Hand Raised" with "Has a Question"; add the muted icon, ordering and raise alert; read `mutedByTeacher`, `raisedHandAt`, `inVR`, `jitsiId` from the native JSON payload
    - _Requirements: 4.1, 4.2, 4.7, 4.8, 4.13, 5.4, 5.5, 5.6, 5.7, 5.9, 6.6, 6.7, 6.8, 6.10, 8.1, 8.2_

  - [ ] 4.4 Implement the Java mute twin and the Android teacher bridge
    - Create `JAVA/MuteWrites.java` (twin of `buildMuteUpdates`, `buildMuteAllUpdates`, `buildLowerHandUpdates`)
    - In `JAVA/TeacherSessionActivity.java` `WebAppInterface` implement `muteStudent`, `unmuteStudent`, `muteAll`, `unmuteAll` and `lowerHand(uid)` each as one `updateChildren`; `muteAll` and `unmuteAll` read `participants` once with `get()`, skip `status == "left"`, and set the Session_Mute_Flag; extend the JSON payload sent to the page with `mutedByTeacher`, `raisedHandAt`, `inVR`, `jitsiId`
    - _Requirements: 4.1, 4.2, 4.7, 4.8, 5.6, 5.7, 8.4_

  - [ ]* 4.5 Write property test for mute update maps
    - File: `JSTEST/prop15-mute-updates.test.js`
    - **Property 15: Mute update maps touch exactly the right fields**
    - **Validates: Requirements 4.1, 4.2, 4.7, 4.8, 5.6**

  - [ ]* 4.6 Write property test for roster row indicators
    - File: `JSTEST/prop17-roster-indicators.test.js`
    - **Property 17: Roster rows show the muted and raised-hand indicators**
    - **Validates: Requirements 4.13, 5.4**

  - [ ]* 4.7 Write property test for the raise alert
    - File: `JSTEST/prop19-raise-alert.test.js`
    - **Property 19: The raise alert fires once per rising edge**
    - **Validates: Requirements 5.5**

  - [ ]* 4.8 Write property test for roster ordering
    - File: `JSTEST/prop21-roster-order.test.js`
    - **Property 21: Roster order puts raised hands first, oldest first**
    - **Validates: Requirements 5.9**

  - [ ]* 4.9 Write property test for the single status rule
    - File: `JSTEST/prop23-status-rule.test.js`, run against the `roster` block loaded from each of the four copies
    - **Property 23: One status rule everywhere**
    - **Validates: Requirements 6.6, 6.7, 6.8, 6.10**

  - [ ]* 4.10 Write JUnit tests for `MuteWrites`
    - File: `JTEST/MuteWritesTest.java`: seeded random cases (at least 100) and the `mute-writes.json` vectors
    - _Requirements: 4.1, 4.2, 4.7, 4.8, 5.6, 5.7, 8.4_

- [ ] 5. Student mute lock, raise hand and VR presence (Requirements 4.3 to 4.12, 5.1 to 5.3, 5.6 to 5.8, 6.1 to 6.5)
  - [ ] 5.1 Implement the student blocks in `vr_classroom.html`
    - In `ASSETS/vr_classroom.html` add the blocks `mic-lock` (`micReducer`, `micToggleNotice`, `micViewModel`), `join-data` (`buildJoinData`), `hand-state` (`toggleHandPlan(handRaised)` returning the next state and the write payload, and `buildLeaveUpdates(room, uid, nowMs)` setting `raisedHand` false, `raisedHandAt` null, `inVR` false), and `vr-presence` (`vrPresenceReducer(state, event)` over join, enterVR, exitVR, leave, disconnect, and `shouldSyncVR(prev, now)`)
    - `toggleMute()` becomes the only function that turns the mic on and goes through `micReducer`; `updateMuteState` and `forceMute` also go through it; initial state `{ micOn: false, locked: null }`
    - Add `setTeacherMuteLock(bool)` (dispatches `lock` / `unlock`; a lock mutes the Jitsi track immediately), `setHandState(bool)`, and `showNotice(text, ms)` (DOM line plus the HUD label on the 3D console)
    - `btn-mic` keeps `onclick="toggleMute()"`, gets `aria-disabled` and a `locked` class with a lock icon from `micViewModel`, and must not use the `disabled` attribute; `renderMicCanvas()` draws a lock and the label `LOCKED`
    - `toggleHand()` calls `toggleHandPlan` and `AndroidBridge.setHandRaised(next)`; keep `raiseHand()` as a shim; the Hand_Button is never disabled by the lock
    - Add `isInVRMode()` and `syncVRPresence()`, called at the end of `enableStereoscopicView`, `disableStereoscopicView`, on the scene `enter-vr` and `exit-vr` events, and on `beforeunload`; it calls `AndroidBridge.setInVR(value)` only when the value changed
    - Create `JSTEST/vectors/join-data.json` and its copy under `app/src/test/resources/vectors/`
    - _Requirements: 4.3, 4.4, 4.5, 4.9, 4.10, 4.11, 5.1, 5.2, 5.3, 5.6, 6.1, 6.2, 6.5, 3.5, 8.1, 8.2_

  - [ ] 5.2 Apply the student blocks to the web student page
    - In `WEB/student.html` add the identical `mic-lock`, `join-data`, `hand-state` and `vr-presence` blocks and wire them to the mic, hand (`raiseHand()` keeps its name and writes `raisedHand` and `raisedHandAt`), notice and VR-state handling that exist on that page; write `inVR` with `db.ref(...).update` and `onDisconnect().set(false)`; use `buildJoinData` where the page writes its participant node; skip HUD parts whose elements do not exist
    - _Requirements: 4.4, 4.5, 4.9, 4.10, 4.11, 5.1, 5.2, 5.3, 6.1, 6.2, 6.4, 6.5, 8.1, 8.2_

  - [ ] 5.3 Implement the Java student lock twin and the Android student bridge
    - Create `JAVA/MuteLock.java` with `initialFor(DataSnapshot existing, Boolean sessionMuted)` (twin of `buildJoinData`'s lock rule) and the leave-updates builder (twin of `buildLeaveUpdates`)
    - In `JAVA/StudentSessionActivity.java`: stop writing `mutedByTeacher=false` in `attachModerationListeners` (fixes D1); on every participant change call `webView.evaluateJavascript("setTeacherMuteLock(" + locked + ")")` and `setHandState(...)`; keep the last known lock and a `volatile teacherMuteLocked` on listener errors; guard `setMuteState(false)` and `toggleMute()` while locked and re-send `setTeacherMuteLock(true)`; stop the session-level `isMuted` listener from calling `forceMute()` or showing a toast on unrelated session changes (fixes D4)
    - Add `setHandRaised(boolean)` (one `updateChildren` of `raisedHand` and `raisedHandAt` with `ServerValue.TIMESTAMP` / `null`, keeping `isHandRaised` in sync), and `setInVR(boolean)` (`inVR` write; `onDisconnect().setValue(false)` when true, `onDisconnect().cancel()` when false)
    - Add `raisedHand=false`, `raisedHandAt=null` and `inVR=false` to `markStudentLeft` and the existing `onDisconnect` update
    - _Requirements: 4.3, 4.5, 4.6, 4.9, 4.12, 5.1, 5.2, 5.6, 5.7, 5.8, 6.1, 6.2, 6.3, 6.4, 8.4_

  - [ ] 5.4 Preserve the lock and reset presence fields on join
    - In `JAVA/StudentHomeActivity.java` (`autoJoinAsParticipant`): `get()` the participant node first, build the join data with `MuteLock.initialFor` (stop hard-coding `mutedByTeacher=false`), set `raisedHand=false`, `raisedHandAt=null`, `inVR=false`, and make the raise-hand button write `raisedHand` and `raisedHandAt` together
    - In `JAVA/JoinSessionActivity.java` merge the existing participant node and the session `isMuted` flag the same way instead of replacing the node with `setValue`
    - _Requirements: 4.10, 5.1, 5.2, 6.5, 8.4_

  - [ ]* 5.5 Write property test for the mute lock invariant
    - File: `JSTEST/prop13-mute-lock-invariant.test.js`
    - **Property 13: The mute lock holds against every input**
    - **Validates: Requirements 3.5, 4.3, 4.5, 4.6, 4.11**

  - [ ]* 5.6 Write property test for unlock and the view model
    - File: `JSTEST/prop14-unlock-view-model.test.js`
    - **Property 14: Unlocking leaves the mic off and enables the control**
    - **Validates: Requirements 4.4, 4.9, 5.3**

  - [ ]* 5.7 Write property test for join data
    - File: `JSTEST/prop16-join-data.test.js` (also checks the `join-data.json` vectors)
    - **Property 16: Joining preserves the lock and resets presence fields**
    - **Validates: Requirements 4.10, 6.5**

  - [ ]* 5.8 Write property test for raise and lower hand
    - File: `JSTEST/prop18-hand-toggle.test.js`
    - **Property 18: Raising and lowering the hand always agree with what is written**
    - **Validates: Requirements 5.1, 5.2**

  - [ ]* 5.9 Write property test for lower-hand and leave updates
    - File: `JSTEST/prop20-lower-and-leave.test.js`
    - **Property 20: Lower-hand and leave updates clear the hand**
    - **Validates: Requirements 5.7, 5.8**

  - [ ]* 5.10 Write property test for the VR flag
    - File: `JSTEST/prop22-vr-flag.test.js`
    - **Property 22: The VR flag follows the VR state**
    - **Validates: Requirements 6.1, 6.2, 6.3**

  - [ ]* 5.11 Write JUnit tests for `MuteLock`
    - File: `JTEST/MuteLockTest.java`: seeded random cases (at least 100) and the `join-data.json` vectors; leave updates; lock kept across a simulated listener error (4.12)
    - _Requirements: 4.10, 4.12, 5.8, 6.3, 6.5, 8.4_

  - [ ]* 5.12 Write example tests for mute-lock timing and notices
    - File: `JSTEST/examples-mute-lock.test.js` with a fake clock: a lock event turns the mic off within 2 s (4.3), a refused toggle shows `Muted by teacher` for 3000 ms (4.11), `Checking mute status…` while the lock is unknown, the lock is kept through a fake-database error followed by a value (4.12)
    - _Requirements: 4.3, 4.11, 4.12_

- [ ] 6. Checkpoint - Ensure all tests pass
  - Ensure all tests pass, ask the user if questions arise.

- [ ] 7. Controller input and button mapping (Requirements 2 and 3)
  - [ ] 7.1 Implement the controller block in `vr_classroom.html`
    - In `ASSETS/vr_classroom.html` add the `controller` block: `CONTROLLER_MAPPING` (gamepadStandard, gamepadOther, gamepadFocus, androidKey as in the design, with Start = `menu` and Select = `recenter`), `mapGamepadButton`, `mapAndroidKey`, `createEdgeDetector`, `createActionGate`, `createControllerDispatcher(handlers, gate, nowFn)` (the design's `onControllerPress` with injected handlers and a 120 ms gate), `pickSelectTarget(laserEl, gazeEl, dpadEl)` (priority laser, gaze, D-pad; null when none), `mapCardboardTap(inVR)` (`'select'` or null), `toggleMenuState(isOpen)`, and `renderHelp(mapping)`
    - Rewrite `pollGamepad()` (keep `setInterval(..., 16)`) to use one edge detector per pad, `mapGamepadButton(index, gp.mapping, !!activeFocusSource)`, skip null pads without throwing, and drop a pad's detector state when it disconnects
    - Route `window.onNativeKey` and the DOM `keydown` shortcuts through `mapAndroidKey` and the dispatcher; in VR_Mode `onScreenTap` calls the dispatcher with `'select'` (Cardboard), outside VR_Mode touch keeps its raycast-at-finger behavior
    - Fix D7: in `executeVRClickOnElement` emit only `click` when the element or an ancestor has `vr-btn-click`; otherwise call the action function directly and do not emit; remove the extra `btnEl.click()`
    - Add `gamepadconnected` / `gamepaddisconnected` listeners with a polling fallback that update `activeController` and call `showNotice('Controller connected: ' + id, 3000)` or the disconnect text
    - Add `#vr-help-overlay` (DOM) and `#vr-help-panel` (camera-locked canvas texture) built from `renderHelp(CONTROLLER_MAPPING)`; `toggleMenu()` flips `isMenuOpen` and shows or hides both; Escape / Back closes it; change the 3D console badge `[START]` to `[SELECT]`
    - Leave `laser-controls`, `leftHand`, `rightHand` and `setupControllerListeners` unchanged
    - _Requirements: 2.1, 2.2, 2.3, 2.4, 2.5, 2.6, 3.1, 3.2, 3.3, 3.4, 3.5, 3.6, 3.7, 3.8, 3.9, 8.1, 8.2_

  - [ ] 7.2 Apply the controller block to the web student page
    - In `WEB/student.html` add the identical `controller` block, a gamepad poll loop (about 60 per second), `onNativeKey`, DOM key handling and a help overlay; map `mic` to `toggleMute()`, `hand` to `raiseHand()`, `menu` to the help overlay, `select` to a click on the A-Frame cursor's `intersectedEl` (via `pickSelectTarget`); skip focus and console actions whose elements do not exist
    - _Requirements: 2.1, 2.2, 2.3, 2.4, 2.5, 2.6, 3.1, 3.2, 3.3, 3.4, 3.5, 3.6, 3.7, 3.8, 8.1, 8.2_

  - [ ] 7.3 Forward all mapped native key codes
    - In `JAVA/StudentSessionActivity.java` `dispatchKeyEvent`, make sure every key code in `CONTROLLER_MAPPING.androidKey` (96, 97, 98, 99, 100, 102, 103, 104, 105, 108, 109, 21, 22, 23, 66, 62, 160, 24, 25) is forwarded to `window.onNativeKey(code, isDown)`; change no other behavior
    - _Requirements: 2.1, 2.3, 3.1, 3.2, 3.3, 3.4_

  - [ ]* 7.4 Write property test for one click per press
    - File: `JSTEST/prop07-one-click-per-press.test.js` (edge detector plus `pickSelectTarget`)
    - **Property 7: One click per press, only when something is targeted**
    - **Validates: Requirements 2.1, 2.2, 2.6**

  - [ ]* 7.5 Write property test for cross-source de-duplication
    - File: `JSTEST/prop08-cross-source-gate.test.js`
    - **Property 8: One action per physical press across input sources**
    - **Validates: Requirements 2.3, 2.6**

  - [ ]* 7.6 Write property test for the mapping table
    - File: `JSTEST/prop09-mapping-table.test.js`
    - **Property 9: Mapping table is single-valued and respects the gamepad layout**
    - **Validates: Requirements 3.1, 3.6, 3.7**

  - [ ]* 7.7 Write property test for controller input versus on-screen button
    - File: `JSTEST/prop10-controller-equals-button.test.js` (controller dispatcher with the `mic-lock` and `hand-state` blocks)
    - **Property 10: Controller input equals the on-screen button**
    - **Validates: Requirements 3.2, 3.4**

  - [ ]* 7.8 Write property test for the menu toggle
    - File: `JSTEST/prop11-menu-toggle.test.js`
    - **Property 11: Menu toggle is an involution**
    - **Validates: Requirements 3.3**

  - [ ]* 7.9 Write property test for the help overlay
    - File: `JSTEST/prop12-help-overlay.test.js`
    - **Property 12: The help overlay lists every mapping entry**
    - **Validates: Requirements 3.8**

  - [ ]* 7.10 Write example tests for controller behavior
    - File: `JSTEST/examples-controller.test.js`: connect and disconnect notice lasts 3000 ms with a fake clock (2.4); a simulated one-second run of `pollGamepad` makes at least 30 polls (2.5); the `laser-controls`, `leftHand`, `rightHand` entities and `setupControllerListeners` text equal their `git HEAD` text (3.9)
    - _Requirements: 2.4, 2.5, 3.9_

- [ ] 8. Reliable teacher flow with moderator rights (Requirement 7)
  - [ ] 8.1 Implement the `teacher-flow` block in `classroom.html`
    - In `WEB/classroom.html` add the `teacher-flow` block: `FLOW_TRANSITIONS`, `flowStep`, `actionsEnabled`, and `buildEndClassPlan(participants)` (sets the session status to the value the existing code writes on end, and lists a kick for every participant with a `jitsiId`)
    - Wire the flow: `webOk` starts Jitsi in the same tick; register `videoConferenceJoined`, `participantRoleChanged` and the failure events before the join completes (check names and payloads against the `external_api.js` version in use); 30 s timer cleared by `joined` emits `timeout`; 5 s timer after `joined` emits `noModerator`; show the failure reason in `#login-error` and a Jitsi-only retry action; show "Moderator rights not granted" and disable mute, kick and end-class when `actionsEnabled` is false
    - With rights confirmed, mute calls `executeCommand('muteRemoteParticipant', jitsiId)`, kick calls `kickParticipant`, end class kicks every other participant then `hangup` then writes the existing closed status; skip the Jitsi call when `jitsiId` is missing but still write the Firebase flags
    - Persist flow state per room code in `sessionStorage`, restore it on load, skip Web_Login when a valid session exists, treat background and foreground as non-transitions, and log each non-null `flowStep().log` to the console with timestamp and outcome
    - _Requirements: 7.1, 7.3, 7.4, 7.5, 7.6, 7.7, 7.8, 7.9, 7.10, 7.11, 7.12, 7.13, 8.1, 8.2_

  - [ ] 8.2 Apply the `teacher-flow` block to the Android teacher page
    - In `ASSETS/teacher_dashboard.html` add the identical `teacher-flow` block and the same wiring in `initJitsiMeetScreen`; on Android `validSession` is emitted at start because `AndroidBridge` exists; persist and restore state through `AndroidBridge.saveFlowState(json)` / `getFlowState()` and log through `AndroidBridge.logFlow(json)` when the bridge exists; end class calls `AndroidBridge.endClass()` after the Jitsi steps
    - _Requirements: 7.1, 7.2, 7.3, 7.4, 7.5, 7.6, 7.7, 7.8, 7.9, 7.10, 7.11, 7.12, 7.13, 8.1, 8.2_

  - [ ] 8.3 Implement the Android teacher-session lifecycle and logging
    - In `ANDROID/AndroidManifest.xml` add `android:configChanges="keyboardHidden|orientation|screenSize|screenLayout|smallestScreenSize"` to `TeacherSessionActivity`
    - In `JAVA/TeacherSessionActivity.java` add `saveFlowState(String)` / `getFlowState()` (SharedPreferences keyed by room code) and `logFlow(String)` (`Log.i("TEACHER_FLOW", ...)`) to the bridge; add `onConsoleMessage` to the `WebChromeClient` so page logs reach logcat; keep `addJavascriptInterface` before `loadUrl`
    - _Requirements: 7.2, 7.11, 7.13_

  - [ ] 8.4 Publish the Jitsi participant id from students
    - In `JAVA/StudentSessionActivity.java` add `setJitsiId(String)` writing `participants/{uid}/jitsiId`; in `ASSETS/vr_classroom.html` call `AndroidBridge.setJitsiId(jitsiRoom.myUserId())` on `CONFERENCE_JOINED`; in `WEB/student.html` write `jitsiId` directly with the same value
    - _Requirements: 7.5, 7.6_

  - [ ]* 8.5 Write property test for the teacher flow state machine
    - File: `JSTEST/prop24-flow-state-machine.test.js`
    - **Property 24: The teacher flow state machine respects its rules**
    - **Validates: Requirements 7.5, 7.7, 7.8, 7.10, 7.11, 7.13**

  - [ ]* 8.6 Write property test for end-class planning
    - File: `JSTEST/prop25-end-class-plan.test.js`
    - **Property 25: Ending the class closes the session and removes everyone**
    - **Validates: Requirements 7.6**

  - [ ]* 8.7 Write example tests for the flow
    - File: `JSTEST/examples-teacher-flow.test.js`: the transition table has separate Web_Login and Jitsi_Login states (7.1); `webOk` starts Jitsi in the same tick (7.3); the 30 s timer emits `timeout` (7.9); a valid session starts at `JITSI_LOGIN` (7.12); exact string `Moderator rights not granted` (7.10)
    - _Requirements: 7.1, 7.3, 7.9, 7.10, 7.12_

  - [ ]* 8.8 Write a Robolectric test for the teacher session load order
    - File: `JTEST/TeacherSessionActivityLoadTest.java`: `addJavascriptInterface` is called before `loadUrl`
    - _Requirements: 7.2_

- [ ] 9. Consistency across copies (Requirement 8)
  - [ ] 9.1 Run the parity script and fix any drift
    - Run `node scripts/check-parity.js`; fix every block mismatch, missing id or `onclick` name, missing path template, and vector-copy mismatch it reports in the files named in Tasks 2 to 8
    - _Requirements: 8.1, 8.2, 8.3, 8.4_

  - [ ]* 9.2 Write the cross-copy write-parity test
    - Files: `JSTEST/prop26-copy-parity.test.js` (every update-map builder and `classifyIdentifier`, `resolveStudent`, `rosterStatus`, `sortRoster`, loaded from each HTML copy, equals the pinned vector output) and `JTEST/Property26VectorsTest.java` (the Java twins `StudentIdentifier`, `MuteWrites`, `MuteLock` equal the same vector output)
    - **Property 26: Web and Android copies produce identical writes**
    - **Validates: Requirements 8.4**

- [ ] 10. Final checkpoint - Ensure all tests pass
  - Ensure all tests pass, ask the user if questions arise.

- [ ] 11. Optional server-side backstop (not in the baseline)
  - [ ]* 11.1 Add a rules backstop for the enrollment join gate
    - In `Teacher-Student-Android-App/database.rules.json` add to the `participants/$studentUid` write rule a condition that the session has no `classId` or that `classes/{classId}/enrolledStudents/{uid}` exists
    - _Requirements: 1.11, 1.12_

  - [ ]* 11.2 Add a rules backstop for the mute lock
    - In `Teacher-Student-Android-App/database.rules.json` add a `.validate` on `participants/$uid/mutedByTeacher` that accepts a change only when the writer is the session teacher, while still allowing the first-join write
    - _Requirements: 4.5, 4.6_

  - [ ]* 11.3 Write emulator rule tests for the backstops
    - File: `JSTEST/rules/rules.test.js` using the Firebase emulator and `@firebase/rules-unit-testing`: a non-enrolled student cannot write a participant node for a class session; a student cannot set their own `mutedByTeacher` from true to false; the teacher can; first join still succeeds
    - _Requirements: 1.11, 1.12, 4.5, 4.6_

## Notes

- Tasks marked with `*` are optional and can be skipped for a faster MVP. Task 11 is entirely optional.
- Each task references specific requirements for traceability.
- Checkpoints ensure incremental validation.
- Property tests validate the universal correctness properties from the design; each is its own sub-task and its own file.
- Unit and example tests validate specific examples, messages and timing.
- Live-server criteria (6.4 `onDisconnect`, 7.4 Jitsi moderator role, 4.3 and 6.9 cross-client timing, 2.5 device poll rate) and 7.14 (the Token_Server issues no Jitsi credentials, so `AgoraTokenServer/server.js` is unchanged) are covered by the manual and emulator checks listed in the design's Testing Strategy, not by tasks here.

## Task Dependency Graph

```json
{
  "waves": [
    { "id": 0, "tasks": ["1.1", "1.2", "2.1", "2.2", "4.1", "5.1"] },
    { "id": 1, "tasks": ["1.3", "2.3", "2.4", "2.5", "2.6", "2.7", "2.8", "4.2", "4.4", "4.5", "4.6", "4.7", "4.8", "5.2", "5.3", "5.5", "5.6", "5.7", "5.8", "5.9", "5.10", "5.12", "7.1", "8.1"] },
    { "id": 2, "tasks": ["2.9", "2.10", "2.11", "4.3", "4.10", "5.11", "7.2", "7.3", "7.4", "7.5", "7.6", "7.7", "7.8", "7.9", "7.10", "8.3", "8.5", "8.6", "8.7"] },
    { "id": 3, "tasks": ["2.12", "4.9", "8.2", "8.4", "8.8"] },
    { "id": 4, "tasks": ["2.13", "5.4", "9.1"] },
    { "id": 5, "tasks": ["9.2"] },
    { "id": 6, "tasks": ["11.1"] },
    { "id": 7, "tasks": ["11.2"] },
    { "id": 8, "tasks": ["11.3"] }
  ]
}
```
