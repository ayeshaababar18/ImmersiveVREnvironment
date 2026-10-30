# Implementation Plan: VR Panel Focus View

## Overview

All product changes go into one file, `Teacher-Student-Android-App/app/src/main/assets/vr_classroom.html`, and are produced by one byte-exact latin-1 Edit_Script (`edit_focus.py`) that builds the target from the `HEAD` blob. The script is grown phase by phase. Each phase adds anchored, ASCII-only operations (the Op IDs D01 to D11 and the gap IDs G01 to G11 in design.md) and is tested against the script's `--dry-run` output, which the harness serves in place of the real file. The real file is written once, in the final verification phase, after the hash precondition is re-checked.

Language: JavaScript for the VR_Page code (A-Frame 1.4.2, three.js). Python for the Edit_Script, the harness, and the Playwright and Hypothesis tests.

All tooling lives under `.kiro/specs/vr-panel-focus-view/verification/` (`harness/`, `edit_focus.py`, `tests/`, `evidence/`, `backups/`). The frozen snapshot lives outside the repo, in `%TEMP%\vrsnap\`.

Rules for every task in this plan:

- Do not edit `vr_classroom.html` before task 13.1. Phases 3 to 11 only write the script, the harness and the tests, and read the file.
- Do not edit `vr_classroom_fixed.html`, other backup files, or any Java or Kotlin file (Req 17.2).
- Insert ASCII only, keep LF, and keep the existing non-ASCII bytes of HEAD unchanged (Req 17.3).

## Tasks

- [ ] 1. Freeze the audited snapshot and build the harness
  - [ ] 1.1 Freeze the audited snapshot outside the repo and record its SHA-256
    - Write `verification/freeze_snapshot.py`. It verifies that `%TEMP%\vrsnap\snapshot_9-53-21.html` exists and that its SHA-256 is `274c9c2e061af67e38e7a752b995fdc1a43a439680e26682b8c8c6827e29204b` (116,941 bytes, CRLF).
    - If the frozen copy is missing, copy the current `vr_classroom.html` there only when its hash equals the audited hash. If the hash differs, stop and report that the other writer changed the file. Do not freeze a different file under the audited name.
    - Write the hash to `%TEMP%\vrsnap\snapshot_9-53-21.html.sha256` and to `verification/audit-baseline.json` together with the HEAD blob hash `e2a0bdda3f11ea5b35a9316a334b6820b80bb438c410434b16f1247e5aeef255` (read through `git show HEAD:...`) and the current file hash and mtime.
    - Record the SHA-256 of each baseline-modified file listed in the "Audit baseline" table of design.md (`.idea/deploymentTargetSelector.xml`, `teacher_dashboard.html`, `StudentHomeActivity.java`, `StudentSessionActivity.java`, `TeacherDashboardActivity.java`, `Teacher-Web-Dashboard/dashboard.html`, `Teacher-Web-Dashboard/index.html`) and the output of `git status --short` into `evidence/baseline-before.json`.
    - The script only reads the repository files.
    - _Requirements: 17.1, 17.2, 18.8, 18.9_

  - [ ] 1.2 Build the harness: static server, headless Chromium with WebGL, CDN stubs, fake share
    - Create `verification/harness/` with a Python module that starts `python -m http.server 8765 --bind 127.0.0.1 --directory <assets dir>` and serves `http://127.0.0.1:8765/vr_classroom.html` without `?test=1`.
    - Add a `page_override` option that serves any file (HEAD blob, frozen snapshot, or the Edit_Script dry-run output) at `/vr_classroom.html` through `page.route`, so the real file is never edited for tests.
    - Launch Playwright for Python with `channel="chrome"` and the arguments `--headless=new --use-gl=angle --use-angle=swiftshader --enable-unsafe-swiftshader --ignore-gpu-blocklist --enable-webgl --autoplay-policy=no-user-gesture-required --mute-audio`.
    - Stub the CDN scripts in the harness only: Jitsi (`lib-jitsi-meet.min.js` on `meet.jit.si` and `alpha.jitsi.net`, and `config.js`), Firebase (`firebase-app.js` and `firebase-database.js`, 8.10.1, with `apps`, `initializeApp`, `database().ref()` and no-op `on`, `off`, `once`, `push`, `set`, `remove`, `child`), and the Google Fonts CSS. Do not stub `aframe.min.js` (network or a vendored `aframe@1.4.2` copy). Abort and record any other external request.
    - Add helpers: `start_test_share(mode)` that calls `window.testShare('landscape' | 'portrait' | 'square')` and waits for `#teacher-video.videoWidth > 0` and a `map` on `#screen-board`; `wait_for_wb_texture()` that waits for `wbTexture` (about 800 ms after load); `draw_on_wb()` plus `refreshWb()`; `simulate_gaze(selector)` that emits `mouseenter`, `fusing`, `click` in order and records the console trace; a controllable `Date.now` clock installed through an init script.
    - Add `ensure_render_stubs(page)`. It defines no-op `renderFocusScreenCanvas` and `renderFocusBoardCanvas` only when the page lacks them. Tests that enter Focus_View before task 11 use it. The page's own functions take over once task 11 is merged.
    - _Requirements: 18.1, 18.7, 17.1_

  - [ ] 1.3 Smoke-test the harness and capture the "before" baseline on the HEAD blob
    - Write `tests/test_harness_smoke.py`. Against the HEAD blob it asserts that `scene.renderer` exists and `renderer.getContext()` is a WebGL context, that `window.testShare('landscape')` produces `#teacher-video.videoWidth > 0` and a `map` on `#screen-board`, and that no non-stubbed external request was made.
    - Save the HEAD-blob baseline to `evidence/part1-before-head.json`: `width`, `height`, `position` and `rotation` of `#screen-board`, `#wb-plane`, `#screen-back`, `#wb-back`, their containers, the world left and right edges of both panels, and the horizontal gap between them.
    - Run the same capture against the frozen snapshot and save it as `evidence/part1-snapshot.json` for the self-check in task 3.3.
    - _Requirements: 18.1, 18.8_

- [ ] 2. Checkpoint - Harness ready
  - Ensure all tests pass, ask the user if questions arise.

- [ ] 3. Write the Edit_Script framework
  - [ ] 3.1 Precondition step: re-check the file hash, stop if it changed, and back up first
    - Create `verification/edit_focus.py` with CLI flags `--dry-run [path]`, `--force`, `--page <path>`.
    - Hash precondition: compute the SHA-256 of the current file bytes. Continue only when it equals the audited snapshot hash `274c9c2e...`, the HEAD hash `e2a0bdda...`, or the hash stored in `verification/backups/last-output.sha256` (the script's own previous output). Otherwise print "file changed since audit, re-run the audit" and exit non-zero. `--force` is the only override, and it prints a warning with both hashes.
    - Concurrent-writer guard: record `(size, mtime_ns, sha256)` at the start, re-read and re-check all three immediately before the write. If any value changed, stop without writing, because another writer is active.
    - Backup: before a real write, copy the current bytes to `verification/backups/vr_classroom.<sha8>.bak` (not into the assets directory, so the backup is not packaged into the APK). On `--dry-run`, skip the write and the backup and write the output to a temp path.
    - After a successful write, store the output hash in `verification/backups/last-output.sha256`.
    - _Requirements: 17.1, 17.2, 17.3_

  - [ ] 3.2 Implement the byte-exact Op engine
    - Read the HEAD blob with `subprocess.check_output(['git','show','HEAD:Teacher-Student-Android-App/app/src/main/assets/vr_classroom.html']).decode('latin-1')` and the current file as bytes decoded as `latin-1`.
    - Add `Op(id, anchor, mode, text)` with modes `insert_before`, `insert_after`, `replace`. Per op, assert `text.count(anchor) == 1` on the text being edited and `op.text.isascii()`.
    - Support named insertion slots so that several sub-tasks can add text to one block (for example the D10 focus block) and the final order follows design.md.
    - Normalize the output to LF only and write with `open(path, 'wb').write(out.encode('latin-1'))`.
    - Register no product ops yet. With an empty op list the output equals the HEAD blob byte for byte.
    - _Requirements: 17.3, 17.4_

  - [ ] 3.3 Add the revert table, post-conditions and the audit self-check
    - Encode the Protected_Code reverts as post-condition assertions on the output (the build starts from HEAD, so each revert holds by construction and the script proves it): H01 (WebXRPolyfill `cardboardConfig`), H05 (`vr-btn-click` body), H07 (`<a-scene renderer=...>`), H10 (`#vr-cursor`, fuse and `gaze-progress`), H06 (no `fs-focus-overlay`, no second `<video>` or `<canvas>`), H12 (original `#vr-hud-console` children), H14 (`refreshPlaneTexture`), H15 (`drawVRButtonBg`, `drawVRBadge`, `drawVRLabels`, `renderMicCanvas`, `renderHandCanvas`, `renderFixScreenCanvas`, `renderLeaveCanvas`), H19 (D-pad console navigation absent), H20 (`executeVRClickOnElement`), H21 (`triggerVRClick`), H22 (existing `keydown` listener), H23 (`pollGamepad`, `onNativeKey`, input HUD style, touch/click handlers, comment edits). Each protected body must appear in the output byte-identical to HEAD.
    - Assert `'\r' not in out`, and assert `[b for b in out_bytes if b > 127] == [b for b in head_bytes if b > 127]`.
    - Assert idempotence: running the build on its own output returns the same bytes.
    - Self-check: print `diff(snapshot, output)` grouped by hunk ID H01 to H28 using the disposition table, and report a discrepancy for any hunk that design.md marks NO CHANGE or KEEP and that differs from the output.
    - Run it with `--dry-run` and the empty op list: the output equals HEAD, and the self-check lists every snapshot hunk as pending or reverted.
    - _Requirements: 17.3, 17.4, 17.2_

  - [ ]* 3.4 Write unit tests for the Op engine
    - Test an anchor that occurs zero times and more than once (the script aborts), a non-ASCII insertion (aborts), CRLF input (normalized), a changed hash (stops), `--force` (warns and continues), and a file whose mtime changes between the first check and the write (stops without writing).
    - _Requirements: 17.3_

- [ ] 4. Checkpoint - Edit_Script framework ready
  - Ensure all tests pass, ask the user if questions arise.

- [ ] 5. Part 1: panel scale, texture color space, whiteboard log (G04, G05)
  - [ ] 5.1 Add the `SCENE_CONFIG` keys and the `updateClassroomPanels` scale logic (D08, D11)
    - D08: insert after `var SCENE_CONFIG = {` the keys `panelScale: 1.12`, `focusDistance: 3.0`, `focusCenterY: 1.9`, `focusWidth: 3.0` (ASCII, one key per line).
    - D11: replace and insert inside `updateClassroomPanels` the snapshot logic of H26. Base sizes come from `SCENE_CONFIG.classroom` or the pixel math and never from current attributes. Screen content plane `dx = deltaW/2` and whiteboard `dx = -deltaW/2`, so the inner edges stay fixed. `dy = 0.2 * deltaH`, giving 70% growth up and 30% down. Back plates get `+0.16` with the same `dx, dy` center. Each Expand_Icon is placed at `(dx + W/2 - 0.25, dy - H/2 + 0.25, 0.03)`. Container rotation still comes from `pixelToWorld` only. Attributes are written with `toFixed(2)`.
    - Leave the HEAD comment lines with existing non-ASCII bytes untouched (they are checked again in task 11.3).
    - Run `--dry-run` and confirm the anchors match once and the post-conditions from 3.3 still pass.
    - _Requirements: 1.1, 1.2, 1.3, 1.4, 1.5, 1.6, 2.1, 2.2, 2.3, 2.4, 2.5, 3.1, 3.2, 3.3, 3.4, 3.5, 6.6, 8.5_

  - [ ] 5.2 Fix the Screen_Texture color space and add the share-start resolution log (G04; D01, D02)
    - D01: after `this.videoTexture.generateMipmaps = false;` insert the G04 block. Set `encoding = THREE.sRGBEncoding` only when `rdr.outputEncoding === THREE.sRGBEncoding`, or `colorSpace = THREE.SRGBColorSpace` only when `rdr.outputColorSpace === THREE.SRGBColorSpace`, and set `anisotropy = rdr.capabilities.getMaxAnisotropy()` when available.
    - D02: after `this.loggedShareMetrics = true;` insert `console.log('[SCREEN-RESOLUTION] Shared video resolution: ' + w + 'x' + h)` using the `#teacher-video` size.
    - Leave the linear filters, `generateMipmaps = false` and the whiteboard texture code as in HEAD.
    - _Requirements: 4.1, 4.2, 4.3, 4.4, 4.5, 4.6_

  - [ ] 5.3 Add the whiteboard canvas resolution log (G05; D10 slot "whiteboard-log")
    - Insert `logWhiteboardCanvasResolution()` before `// Update panels on front wall according to panorama pixel mapping`. It logs `[WHITEBOARD-RESOLUTION] Canvas resolution: WxH` and calls `console.warn('[WHITEBOARD-WARNING] Whiteboard canvas width (Wpx) is under 1600 px wide!')` only when the width is below 1600.
    - Expose `window.logWhiteboardCanvasResolution` and register `window.addEventListener('load', logWhiteboardCanvasResolution)` as a new listener. The existing `load` handler stays unedited.
    - Do not touch `wb-canvas` (it stays 1200x800 from HEAD) or the drawing code.
    - _Requirements: 5.1, 5.2, 5.3, 5.4, 17.5_

  - [ ]* 5.4 Write property test for panel sizes and idempotence
    - **Property 1: Panel sizes follow panelScale and the Panel_Scaler is idempotent**
    - Hypothesis, at least 100 iterations, `panelScale` in [1.0, 2.0] set through `SCENE_CONFIG` then `updateClassroomPanels()`. Tolerance 0.005 m for sizes, 0.01 m for back-plate margins. Second run must leave all attributes unchanged. Tag: **Feature: vr-panel-focus-view, Property 1**.
    - **Validates: Requirements 1.2, 1.3, 1.4, 1.5, 1.6, 3.1, 3.2, 3.3, 3.4**

  - [ ]* 5.5 Write property test for fixed inner edges, 70/30 growth and no overlap
    - **Property 2: Inner edges stay fixed, growth is 70/30, panels never overlap**
    - Compare each generated `panelScale` with the layout at 1.0: inner edges within 1 mm, top edge rises 0.7 and bottom edge drops 0.3 of the height increase, container rotation unchanged, back plates centered, icon at bottom-right, world horizontal extents disjoint.
    - **Validates: Requirements 2.1, 2.2, 2.3, 2.4, 2.5, 3.5, 8.5**

  - [ ]* 5.6 Write property test for Screen_Texture quality
    - **Property 3: Screen_Texture quality depends only on the renderer**
    - Generate renderer encoding in {sRGB, linear} and max anisotropy in [1, 16] by overriding the renderer properties, call `resetTexture()` several times, and check filters, `generateMipmaps`, anisotropy, color space if and only if sRGB, and the `[SCREEN-RESOLUTION]` log text equal to the `#teacher-video` size.
    - **Validates: Requirements 4.1, 4.2, 4.3, 4.4, 4.5**

  - [ ]* 5.7 Write property test for the whiteboard warning threshold
    - **Property 4: Whiteboard canvas warning threshold**
    - Set `#wb-canvas` width in [200, 4000], call `logWhiteboardCanvasResolution()`, and check the resolution log always appears and a warning containing the width appears if and only if width < 1600. Restore the canvas size after each example.
    - **Validates: Requirements 5.1, 5.2, 5.3**

- [ ] 6. Checkpoint - Part 1 complete
  - Ensure all tests pass, ask the user if questions arise.

- [ ] 7. Focus entities and controller (G01, G02, G03, G06, G07, G10)
  - [ ] 7.1 Add the focus scene entities (G01; D07)
    - Insert before `</a-scene>` the `#focus-dim-sphere` (radius 10, flat black, opacity 0.9, `side:back`, `depthWrite:false`, hidden, no `animation` attribute, no `clickable`, no `vr-btn-click`) and `#focus-container` with `#focus-plane` (`focus-view-sync`, `depthTest:true`, `transparent:false`, `side:double`, `render-order="9990"`, color `#111827`), `#focus-wait-text` ("Waiting for screen share...") and `#focus-exit-btn` ("X Exit", `class="clickable"`, `vr-btn-click="action: exit-focus"`, `focus-action="kind: exit"`, `render-order="9995"`), exactly as in G01.
    - Verify in the dry-run output that no `vr-camera-focus`, `fs-focus-overlay` or second `<video>`/`<canvas>` exists.
    - _Requirements: 6.1, 6.2, 6.3, 6.4, 6.5, 15.4, 15.5, 16.1_

  - [ ] 7.2 Add the `focus-action` and `focus-view-sync` components and `dispatchFocusAction` (G02, G07 component; D03, D10 slot "dispatch")
    - D03: insert before `    function createCapGradientTexture(` the `focus-action` component (listens for `click` on the element and its children and calls `window.dispatchFocusAction(kind, target)`) and the `focus-view-sync` component whose `tick` calls `window.syncFocusTexture` and `window.syncFocusGeometry` inside a try/catch that warns once.
    - D10 slot "dispatch": `FOCUS_DEBOUNCE_MS = 350`, `focusLastAccepted`, and `dispatchFocusAction(kind, target)` with the guards from G02 (exit inert while closed, icon inert while open, unknown target ignored, 350 ms debounce per logical action key `focus-screen`, `focus-board`, `exit-focus`) and `window.dispatchFocusAction`.
    - Do not edit `vr-btn-click`. Unknown actions keep falling through to its existing log and pulse.
    - _Requirements: 16.1, 16.2, 16.3, 16.4, 9.1, 17.4_

  - [ ] 7.3 Make the Expand_Icons focus entry points (G03; D05)
    - Keep the HEAD icon markup if present, otherwise insert the `#screen-expand-btn` and `#wb-expand-btn` markup (with `#screen-expand-tex`, `#wb-expand-tex`, `class="clickable"`, `vr-btn-click`) after the "TEACHER'S SCREEN" and "WHITEBOARD" text lines.
    - Add `focus-action="kind: icon; target: screen"` to `#screen-expand-btn` and `focus-action="kind: icon; target: board"` to `#wb-expand-btn`.
    - The icons stay children of the panel containers so they hide with the panels.
    - _Requirements: 8.1, 8.2, 8.3, 8.4, 16.1_

  - [ ] 7.4 Add focus state, pure layout functions and helpers (G06; D10 slots "state", "pure", "helpers")
    - Insert `activeFocusSource`, `focusState`, `computeFocusAnchor(camX, camZ, fwdX, fwdZ, distance)` (fallback to -Z when the forward vector is vertical, `yaw = atan2(-fx, -fz)`), `computeFocusSize(source, rawAspect, width, centerY, barTopY, clearance)` (16:9 screen fallback, 1.5 board fallback, board clamp [1.0, 2.0], raise only), `getControlsBarTopY()` (non-clickable `A-PLANE` children of `#vr-hud-console`, fallback 0.72), `getFocusAspect(source)`, `getFocusRefs()`.
    - Expose `window.computeFocusAnchor` and `window.computeFocusSize` for the tests.
    - _Requirements: 13.1, 13.2, 13.4, 13.5, 13.6, 13.7, 13.8, 14.1, 14.2_

  - [ ] 7.5 Add apply, enter, exit, toggle and texture sync (G06; D10 slots "apply", "enter-exit", "sync")
    - Insert `applyFocusSize`, `enterFocusMode`, `exitFocusView`, `toggleFocus`, `syncFocusTexture` and the `window.*` exposures as in G06.
    - Entry fixes the anchor and centers the sphere only when the view was closed. A target switch keeps both. Enter returns before hiding any panel when `#focus-container` or `#focus-plane` is missing. Panels are hidden through `visible` on `#screen-container` and `#whiteboard-container` only. `#vr-hud-console` is never hidden. The sphere animation is attached on enter and exit only (fade 0 to 0.9 and to 0 over 250 ms, hide after 260 ms, timer cleared on re-entry).
    - `syncFocusTexture` returns early while closed, assigns the same `map` object (`#screen-board` mesh material map, or `wbTexture`) only when the reference changed, sets color `0xffffff` or `0x111827`, and toggles `#focus-wait-text`. It constructs no `THREE.VideoTexture`, `THREE.CanvasTexture`, `<video>` or `<canvas>`.
    - _Requirements: 6.5, 7.4, 7.5, 7.6, 7.7, 9.5, 10.1, 10.2, 10.3, 10.4, 11.1, 11.2, 11.3, 11.4, 11.5, 11.6, 12.1, 12.2, 12.3, 13.1, 13.3, 14.1, 14.2, 15.1, 15.2, 15.3, 17.6_

  - [ ] 7.6 Add per-frame geometry sync and the Escape listener (G07, G10; D10 slots "geometry", "escape")
    - Insert `syncFocusGeometry()` (re-applies the size when the effective aspect changed by 1e-4 or more) and `window.syncFocusGeometry`.
    - Insert one new `keydown` listener right after `window.toggleFocus = toggleFocus;` that calls `exitFocusView()` for Escape (key or keyCode 27) only while `activeFocusSource` is set, without `preventDefault`. The existing listener stays at HEAD bytes.
    - _Requirements: 9.2, 9.3, 9.4, 13.9_

  - [ ]* 7.7 Write property test for Focus_Plane size and clearance
    - **Property 5: Focus_Plane size and clearance**
    - Pure-function test through `page.evaluate` on `computeFocusSize`: source in {screen, board}, raw aspect including 0, NaN and extreme values, any bar top height. Check width, effective-aspect height, bottom edge >= barTop + 0.12, and center never lower than the configured center.
    - **Validates: Requirements 13.4, 13.5, 13.6, 13.7, 13.8, 13.9, 14.1, 14.2**

  - [ ]* 7.8 Write property test for the world-fixed anchor
    - **Property 6: Anchor is straight ahead at the configured distance and stays fixed**
    - Generate camera position, yaw and pitch, enter Focus_View, check the horizontal distance, the plane normal pointing back at the camera, the sphere centered on the camera, then move and turn the camera and check the container is unchanged. A target switch keeps position and yaw. Include a straight-up and straight-down camera.
    - **Validates: Requirements 13.1, 13.2, 13.3, 15.3**

  - [ ]* 7.9 Write property test for source texture identity
    - **Property 7: The Focus_Plane shows the source texture object**
    - Generate sequences of `testShare` modes, `resetTexture()`, share end, whiteboard redraw and `refreshWb()` while open. One frame after each change, check `map` identity with `#screen-board` or `wbTexture`, the Waiting_Look (null map, `#111827`, wait text visible) without a map, and count constructions of `THREE.VideoTexture`, `THREE.CanvasTexture`, `<video>` and `<canvas>` (must be zero from the focus code).
    - **Validates: Requirements 11.1, 11.2, 11.3, 11.4, 11.6, 12.1, 12.2, 12.3**

  - [ ]* 7.10 Write property test for enter and exit restoring the classroom
    - **Property 9: Entering and leaving focus restores the classroom**
    - Generate `panelScale` and enter, switch and exit sequences ending closed. Compare position, rotation, scale, width, height and visibility of both containers and their children with the pre-entry record after the fade. While open, only `visible` of the two containers differs.
    - **Validates: Requirements 9.5, 10.1, 10.2, 10.3, 10.4, 17.6**

  - [ ]* 7.11 Write property test for one action per burst
    - **Property 10: One action per burst**
    - Generate bursts of N >= 1 activations through the cursor click, controller trigger path and `window click` to `triggerVRClick`, all inside 350 ms using the harness clock. The target changes exactly once. An activation 350 ms or more after the accepted one is accepted.
    - **Validates: Requirements 16.3, 16.4**

  - [ ]* 7.12 Write example tests for the initial state, the dim sphere and the gaze exit
    - `test_initial_state_and_no_load_actions`: all focus entities exist and are hidden, no canvas or video texture is created at load, `SCENE_CONFIG.focusWidth === 3.0`, no resolution log other than Req 4 and 5 (6.1 to 6.6, 17.5).
    - `test_dim_sphere_fade`: opacity samples at 0, 125 and 300 ms on enter and exit, hidden after exit, sphere has no `vr-btn-click` and is not hit by the raycaster (15.1, 15.2, 15.4).
    - `test_gaze_event_order_exit`: `mouseenter`, `fusing`, `click` on `#focus-exit-btn` exits Focus_View and the Fuse_Ring starts as for existing buttons (16.2, 16.5, 18.7).
    - Use `ensure_render_stubs` until task 11 is merged.
    - _Requirements: 6.1, 6.2, 6.3, 6.4, 6.5, 6.6, 15.1, 15.2, 15.4, 16.2, 16.5, 17.5_

- [ ] 8. Checkpoint - Focus entities and controller complete
  - Ensure all tests pass, ask the user if questions arise.

- [ ] 9. Controls_Bar wings and Entry_Buttons (G08)
  - [ ] 9.1 Add the wing planes and the Screen and Board Entry_Buttons (G08; D06)
    - Insert as the last children of `#vr-hud-console`, after the `vr-btn-leave` button and before its closing `</a-entity>`: two wing background planes at `-1.45 0 -0.01` and `1.45 0 -0.01` (0.6 x 0.65, color `#0b1329`, opacity 0.95), `#vr-btn-focus-board` at `-1.45 -0.04 0.02` and `#vr-btn-focus-screen` at `1.45 -0.04 0.02` (0.44 x 0.44, `class="clickable"`, `vr-btn-click="action: focus-board"` and `focus-screen`, `focus-action="kind: entry; target: ..."`), their texture child planes (`vr-btn-focus-board-tex`, `vr-btn-focus-screen-tex`, `src:#cvs-btn-focus-board` and `#cvs-btn-focus-screen`) and the "BOARD" and "SCREEN" labels.
    - Do not move, resize or reorder any original child. The bar top edge must stay unchanged, so `getControlsBarTopY()` still returns about 0.718 m.
    - _Requirements: 7.1, 7.2, 7.3, 7.7, 16.1_

  - [ ]* 9.2 Write example test that the existing controls are unchanged
    - `test_existing_controls_unchanged`: serialize the attributes of the original mic, hand, screen and leave buttons, their texture planes, labels and the original bar background, and compare with the HEAD blob loaded through the harness. Also check that the new bar children are the only difference in the `#vr-hud-console` subtree.
    - _Requirements: 7.3, 17.4_

  - [ ]* 9.3 Write property test for the focus state machine
    - **Property 8: Focus state machine**
    - Hypothesis stateful test over {Entry Screen, Entry Board, Icon Screen, Icon Board, Exit button, Escape} with at least 350 ms of harness clock between steps, compared with a reference model. While open, both containers and both icons are not visible, and `#vr-hud-console` stays visible.
    - **Validates: Requirements 7.4, 7.5, 7.6, 7.7, 8.3, 8.4, 9.1, 9.2, 9.4**

  - [ ]* 9.4 Write example test for draw order and bar visibility
    - `test_draw_order_pixels`: with Focus_View open, sample canvas pixels. Bar pixels match the no-focus baseline, background pixels are at most 15% of the baseline brightness, and the Focus_Plane does not cover the bar from the camera (projected bounds).
    - _Requirements: 14.3, 15.5, 7.7_

  - [ ]* 9.5 Write example test for the 2D mouse path
    - `test_mouse_path_2d`: in 2D mode, real mouse move and click through the reticle path (`look-controls` rotation until the raycaster hits, then `MouseEvent('click')` on `window`) on an Entry_Button, an Expand_Icon and the Exit_Button, each with hover feedback and one accepted action.
    - _Requirements: 16.2, 16.6_

- [ ] 10. Checkpoint - Controls_Bar entries complete
  - Ensure all tests pass, ask the user if questions arise.

- [ ] 11. 256-px icon renderers and byte-exactness (G09, G11)
  - [ ] 11.1 Add the three 256-px canvases and keep the restored canvas sizes (G09; D04)
    - After the `cvs-btn-leave` canvas line insert `cvs-btn-focus-screen`, `cvs-btn-focus-board` and `cvs-icon-expand`, each `width="256" height="256"` with the same inline style as the neighbors.
    - Verify through the output assertions that `wb-canvas` is `1200x800` and `cvs-btn-mic`, `cvs-btn-hand`, `cvs-btn-screen`, `cvs-btn-leave` are `256x256` (HEAD bytes).
    - _Requirements: 5.4, 7.2, 17.4_

  - [ ] 11.2 Add the 256-px icon renderers and the three init calls (G09; D09)
    - Insert `renderFocusScreenCanvas`, `renderFocusBoardCanvas` and `renderExpandIconCanvas` before `function initVRButtonCanvases() {`, in the style of `renderHandCanvas`: `roundRect(ctx, 12, 12, 232, 232, 40)`, 8 px white stroke, label at y 196, sub-label at y 226, fill `rgba(59, 130, 246, 0.95)` when active and `rgba(30, 41, 59, 0.95)` otherwise. The expand icon uses `lineWidth = 14`. Each ends with `refreshPlaneTexture(...)` for its texture plane (`vr-btn-focus-screen-tex`, `vr-btn-focus-board-tex`, `screen-expand-tex`, `wb-expand-tex`). They do not use `selectedVRButtonIndex` or the H15 helpers.
    - Insert the three calls after `renderHandCanvas();` in `initVRButtonCanvases`.
    - `refreshPlaneTexture` stays at HEAD bytes.
    - _Requirements: 7.1, 7.2, 8.1, 17.4_

  - [ ] 11.3 Restore HEAD comment lines and finalize byte-exactness (G11)
    - Confirm that the `updateClassroomPanels` comment lines with existing non-ASCII bytes (the "1. SCREEN SHARE panel" and "2. WHITEBOARD panel" blocks and their "Configured ... at r=25" lines) are copied from the HEAD blob, not retyped.
    - Run `--dry-run` with all ops registered. Check `'\r' not in out`, the non-ASCII byte sequence equals HEAD, every protected body is byte-identical, and the second run returns the same bytes.
    - Review the self-check output: every snapshot hunk H01 to H28 must be classified as the table says, with no discrepancy on NO CHANGE or KEEP hunks.
    - _Requirements: 17.3, 17.4, 2.5_

  - [ ]* 11.4 Write property test for Edit_Script convergence
    - **Property 11: Edit_Script is byte-exact and convergent**
    - From each starting file in {HEAD blob, audited snapshot, a previous script output} (via `--dry-run`; all three hashes are in the allowed set, so `--force` is not needed), the output bytes are identical. The output has no `\r`, its non-ASCII sequence equals HEAD, and the HEAD lines outside the whitelisted regions appear unchanged and in order.
    - **Validates: Requirements 17.1, 17.2, 17.3, 17.4**

  - [ ]* 11.5 Write unit tests for the icon renderers and canvas sizes
    - Check canvas sizes (256 and 1200x800), that each new renderer draws non-transparent pixels in the center of the 256 canvas (not only the top-left quarter), and that the active and inactive fills differ.
    - _Requirements: 5.4, 7.1, 7.2, 8.1_

- [ ] 12. Checkpoint - Script complete, dry-run output verified
  - Ensure all tests pass, ask the user if questions arise.

- [ ] 13. Apply the script and run the full verification
  - [ ] 13.1 Apply the Edit_Script to the real file after re-checking the precondition
    - Capture `git status --short` and `git diff --stat` into `evidence/git-before.txt`.
    - Re-check the current file hash against the allowed set (audited snapshot, HEAD, last output). If it matches none of them, stop and report to the user that another writer changed the file. Do not use `--force` without the user's decision.
    - Run `edit_focus.py` for real: backup to `verification/backups/`, write, store the output hash. Run it a second time and confirm the file bytes are unchanged.
    - Re-hash all baseline-modified files from task 1.1 and confirm they are unchanged. Confirm `vr_classroom_fixed.html` and all Java and Kotlin files are unchanged.
    - _Requirements: 17.1, 17.2, 17.3, 17.4, 18.9_

  - [ ] 13.2 Verify Part 1: panel size and edge log before and after
    - Write `tests/verify_part1.py` and save `evidence/part1-after.json` against the real file with `testShare('landscape')`: sizes, positions, rotations and world left and right edges of both panels at `panelScale` 1.0 ("before") and 1.12 ("after"), and the measured gap between the Screen_Panel left edge and the Whiteboard_Panel right edge (must be positive).
    - Compare with `evidence/part1-before-head.json` from task 1.3: inner edges unchanged within 1 mm, growth 70/30, rotations unchanged. Write the before and after table to `evidence/part1-section.md`.
    - Capture the `[SCREEN-RESOLUTION]` and `[WHITEBOARD-RESOLUTION]` and `[WHITEBOARD-WARNING]` console lines.
    - _Requirements: 18.1, 1.2, 1.3, 1.4, 1.5, 2.1, 2.2, 2.3, 2.4, 4.5, 5.1, 5.2_

  - [ ] 13.3 Verify screen focus: plane size, texture identity, clearance, exit restores transforms
    - Write `tests/verify_screen_focus.py`. With `testShare('landscape')`, enter Focus_View on the screen through `#vr-btn-focus-screen` and record: plane about 3.0 x 1.7 m, `focusPlane.material.map === screenBoard.material.map` printed as `true`, bar top edge, plane bottom edge and their difference (at least 0.12 m) for aspects 16:9, 4:3, 1:1 and 9:16, and `#vr-hud-console` still visible.
    - Exit through the same Entry_Button and record the position, rotation and size of both Real_Panels before entry and after exit with an equality verdict, and that the focus entities are hidden.
    - Write the results to `evidence/screen-focus-section.md`.
    - _Requirements: 18.2, 18.3, 18.4, 18.5, 11.1, 13.4, 13.5, 14.1, 7.6, 10.4_

  - [ ] 13.4 Verify whiteboard focus: Escape exit, X exit through simulated gaze, fusing and click
    - Write `tests/verify_whiteboard_focus.py`. Enter Focus_View on the whiteboard through `#vr-btn-focus-board`, record `focusPlane.material.map === wbTexture` as `true`, draw on the board and show the plane updates, then exit with an Escape `keydown` and confirm the panels are restored.
    - Enter again and exit with `#focus-exit-btn` using `mouseenter`, `fusing`, `click` in order. Record the console trace ending in `[FOCUS-VIEW] Exiting focus mode`. Repeat the click path through the `triggerVRClick` route and show that a duplicate click inside 350 ms causes one exit.
    - Write the results to `evidence/whiteboard-focus-section.md`.
    - _Requirements: 18.6, 18.7, 9.1, 9.2, 11.2, 11.5, 16.3, 16.4, 16.5_

  - [ ] 13.5 Record git status, git diff --stat, the no-edit statement and the unverified list
    - Write `verification/record_evidence.py`. It captures `git status --short` and `git diff --stat` after the script run, compares them with `evidence/git-before.txt`, and re-hashes every baseline-modified file against `evidence/baseline-before.json`.
    - Assemble `evidence/verification-record.md` from the Part 1, screen focus and whiteboard focus sections plus the git output. It states that the screen-share code, whiteboard code, Firebase code, Jitsi code and all Java and Kotlin files have no edits from this feature (backed by the byte-identity assertions and the hash comparison), and names the pre-existing uncommitted files as the baseline.
    - End the record with the unverified list: real headset rendering and fuse timing with the Cardboard polyfill, Android WebView behavior and `AndroidBridge`, hardware Back key, physical controllers and gamepads, long phone taps over 350 ms, and GPU-specific color and anisotropy (SwiftShader only).
    - _Requirements: 18.8, 18.9, 18.10, 17.1, 17.2_

- [ ] 14. Final checkpoint - Verification record complete
  - Ensure all tests pass, ask the user if questions arise.

## Notes

- Tasks marked with `*` on the checkbox are optional and can be skipped for a faster MVP. Core implementation and verification tasks are never optional.
- Tasks 3 to 11 never write the real `vr_classroom.html`. Only task 13.1 does, after the hash precondition is re-checked. The design records that another writer was modifying the file, so a changed hash at that point stops the work and goes back to the user.
- The precondition accepts three hashes: the audited snapshot, the HEAD blob and the script's own previous output. The last two are needed for the convergence property (Property 11) and for re-runs. `--force` bypasses the check. Whether to keep this set or restrict it to the snapshot hash is open decision 5.
- Several sub-tasks add text to the same D10 region. They use named slots in the Op engine so that the final order follows design.md, and they run in separate waves because they all edit `edit_focus.py`.
- Until task 11 is merged, tests that enter Focus_View use `ensure_render_stubs`, because `enterFocusMode` calls the icon renderers.
- Property tests carry the tag `Feature: vr-panel-focus-view, Property N` and run at least 100 Hypothesis iterations.
- The open decisions in design.md ("Open decisions") are not settled by these tasks. Each task implements the stated default:
  1. Other writer on `vr_classroom.html`: task 13.1 backs up and rebuilds from HEAD, and stops if the hash is outside the allowed set. The owner of the other writer must stop it first.
  2. Gaze fuse: restored to the HEAD `#vr-cursor` bytes (task 3.3 post-condition H10, verified by task 7.12 and 13.4).
  3. Wings placement of the Screen and Board buttons: task 9.1 (G08), Board at x -1.45 and Screen at x +1.45 inside `#vr-hud-console`.
  4. Portrait share height (no cap, Req 13.5) and small Expand_Icons (0.45 m at about 23.5 m): tasks 7.4 and 7.3 follow the requirements as written. The 9:16 case is measured in task 13.3.
  5. Hash precondition set: task 3.1 (three hashes), task 13.1 (stop on mismatch).
- Other known risks that these tasks do not change: no hardware Back handling, and the `[WHITEBOARD-WARNING]` on every load at 1200 px.

## Traceability

### Design gaps G01 to G11 and Edit_Script ops D01 to D11

| Gap | Subject | Op | Implemented in | Verified in |
|---|---|---|---|---|
| G01 | Focus entities (sphere, container, plane, wait text, exit button) | D07 | 7.1 | 7.12, 9.4 |
| G02 | `focus-action` component and `dispatchFocusAction` | D03, D10 "dispatch" | 7.2 | 7.11, 9.3, 9.5 |
| G03 | Expand_Icons with `focus-action` | D05 | 7.3 | 9.3 |
| G04 | Screen_Texture color space and anisotropy | D01, D02 | 5.2 | 5.6 |
| G05 | Whiteboard canvas resolution log | D10 "whiteboard-log" | 5.3 | 5.7 |
| G06 | Focus state, pure layout, enter, exit, toggle, texture sync | D10 "state", "pure", "helpers", "apply", "enter-exit", "sync" | 7.4, 7.5 | 7.7, 7.8, 7.9, 7.10 |
| G07 | `focus-view-sync` component and per-frame geometry | D03, D10 "geometry" | 7.2, 7.6 | 7.7 |
| G08 | Wings and Entry_Buttons in the Controls_Bar | D06 | 9.1 | 9.2, 9.3, 9.4 |
| G09 | 256-px canvases and icon renderers | D04, D09 | 11.1, 11.2 | 11.5 |
| G10 | Escape listener | D10 "escape" | 7.6 | 9.3, 13.4 |
| G11 | LF endings, ASCII-only inserts, HEAD comments kept | D11 (comments), engine | 3.2, 3.3, 11.3 | 11.4, 13.1 |

Op D08 (`SCENE_CONFIG` keys) and D11 (`updateClassroomPanels`) are implemented in 5.1 and verified in 5.4, 5.5 and 13.2.

### Audit hunks H01 to H28

| Hunk | Verdict | Handled in |
|---|---|---|
| H01 | REVERT | 3.3 (post-condition) |
| H02 | FIX | 5.2 |
| H03 | FIX | 5.2 (video log), 5.3 (whiteboard log) |
| H04 | KEEP, extend | 7.2 |
| H05 | REVERT | 3.3, 7.2 |
| H06 | REVERT | 3.3, 7.1 |
| H07 | REVERT | 3.3 |
| H08 | REVERT / FIX | 11.1 |
| H09 | KEEP, extend | 7.3 |
| H10 | REVERT | 3.3, 7.12 |
| H11 | REMOVE | 7.1 |
| H12 | REVERT | 3.3, 9.1, 9.2 |
| H13 | NO CHANGE | 5.1 |
| H14 | REVERT | 3.3, 11.2 |
| H15 | REVERT | 3.3 |
| H16 | FIX | 11.2 |
| H17 | FIX | 11.2 |
| H18 | NO CHANGE | 11.2 |
| H19 | REMOVE | 3.3 |
| H20 | REVERT | 3.3 |
| H21 | REVERT | 3.3, 7.11 |
| H22 | REVERT | 3.3, 7.6 |
| H23 | REVERT | 3.3 |
| H24 | REPLACE | 7.4, 7.5 |
| H25 | ADD | 7.6 |
| H26 | KEEP (logic), FIX (bytes) | 5.1, 11.3 |
| H27 | FIX | 3.2, 3.3 |
| H28 | FIX | 3.3, 11.3 |

Task 3.3 prints the self-check for all 28 hunks and task 11.3 requires that none of them is reported as a discrepancy.

### Requirements to tasks

Every requirement 1.1 to 18.10 appears in at least one task `_Requirements_` line or `Validates` line. The primary implementing tasks are: Req 1 to 3 in 5.1; Req 4 in 5.2; Req 5 in 5.3 and 11.1; Req 6 in 7.1 and 5.1; Req 7 in 9.1, 7.5 and 11.2; Req 8 in 7.3 and 5.1; Req 9 in 7.2, 7.5 and 7.6; Req 10 to 15 in 7.1, 7.4, 7.5 and 7.6; Req 16 in 7.2, 7.3, 9.1; Req 17 in 3.1 to 3.3, 11.3 and 13.1; Req 18 in 13.2 to 13.5.

## Task Dependency Graph

```json
{
  "waves": [
    { "id": 0, "tasks": ["1.1"] },
    { "id": 1, "tasks": ["1.2"] },
    { "id": 2, "tasks": ["1.3"] },
    { "id": 3, "tasks": ["3.1"] },
    { "id": 4, "tasks": ["3.2"] },
    { "id": 5, "tasks": ["3.3", "3.4"] },
    { "id": 6, "tasks": ["5.1"] },
    { "id": 7, "tasks": ["5.2"] },
    { "id": 8, "tasks": ["5.3"] },
    { "id": 9, "tasks": ["5.4", "5.5", "5.6", "5.7"] },
    { "id": 10, "tasks": ["7.1"] },
    { "id": 11, "tasks": ["7.2"] },
    { "id": 12, "tasks": ["7.3"] },
    { "id": 13, "tasks": ["7.4"] },
    { "id": 14, "tasks": ["7.5"] },
    { "id": 15, "tasks": ["7.6"] },
    { "id": 16, "tasks": ["7.7", "7.8", "7.9", "7.10", "7.11", "7.12"] },
    { "id": 17, "tasks": ["9.1"] },
    { "id": 18, "tasks": ["9.2", "9.3", "9.4", "9.5"] },
    { "id": 19, "tasks": ["11.1"] },
    { "id": 20, "tasks": ["11.2"] },
    { "id": 21, "tasks": ["11.3"] },
    { "id": 22, "tasks": ["11.4", "11.5"] },
    { "id": 23, "tasks": ["13.1"] },
    { "id": 24, "tasks": ["13.2", "13.3", "13.4"] },
    { "id": 25, "tasks": ["13.5"] }
  ]
}
```
