# Design Document: VR Panel Focus View

## Overview

This design starts with an audit of the code that already exists in `Teacher-Student-Android-App/app/src/main/assets/vr_classroom.html` (the VR_Page) against every requirement and the preservation constraints. It then specifies only the gaps and corrections, using the exact function and entity names that already exist, so that nothing is added twice.

Language for all code samples: JavaScript (the VR_Page is a single HTML file with A-Frame 1.4.2 and three.js). The verification tooling is Python (Playwright and Hypothesis).

### Headline findings

1. **The file is being rewritten by another writer while this design is produced.** During the audit, `vr_classroom.html` changed on disk from 106,570 bytes (modified 9:28:33 PM) to 116,941 bytes (modified 9:53:21 PM). The workspace search also returned an earlier layout (a world-fixed `focus-container`, a `focus-dim-sphere` of radius 35, and a four-button bar) that neither later read of the disk reproduced. The audit below is pinned to one immutable snapshot (see "Audit baseline"). The Edit_Script refuses to run against content whose hash is not in the allowed set (the audited snapshot, the HEAD blob, or the script's own previous output) unless forced. Whether that set is right is open decision 5 below.
2. **The in-progress code is not the implementation described in the task brief.** The brief lists a world-fixed `focus-container` and a Dim_Sphere. The snapshot has neither element. It has a camera-locked group `#vr-camera-focus`, a 2D HTML overlay `#fs-focus-overlay`, and about 1,100 changed lines, most of them in Protected_Code (gamepad, keyboard, `triggerVRClick`, existing button renderers, the Controls_Bar, the cursor, the WebXR polyfill setup, canvas sizes).
3. **The cleanest correction is a deterministic rebuild.** Because the drift is wide, the Edit_Script builds the target from the `HEAD` blob plus a fixed list of anchored, ASCII-only insertions and replacements. The audit tables say which parts of the snapshot are already identical to the target ("no change") so the reviewer can see that nothing correct is lost. A self-check prints `diff(snapshot, target)` and classifies every differing hunk against the tables below.

### Design decisions in one place

| Decision | Choice | Reason |
|---|---|---|
| How new elements receive actions without editing `vr-btn-click` | New additive A-Frame component `focus-action` registered next to `focus-view-sync`. Every new element keeps `vr-btn-click="action: ..."` for hover, fuse and click feedback. | Req 16.1 and 17.4. `vr-btn-click` and `executeVRClickOnElement` stay byte-identical to HEAD. Unknown actions in `vr-btn-click` only log and pulse the scale. |
| Focus placement | World-fixed `#focus-container` (child of `a-scene`), positioned once at entry from the camera world yaw. | Req 13.1 to 13.3. A camera-locked or fixed `0 1.9 -3` container both violate it. |
| Dim backdrop | New `#focus-dim-sphere`, radius 10, centered on the camera at entry. | Req 6.3, 15. Radius 35 would sit behind the panorama (radius 25) and the depth test would hide it. |
| Controls_Bar entries | Two "wing" background planes and two buttons appended inside `#vr-hud-console`, one wing on each side. Existing bar children are untouched. | Req 7.3. Replacing or moving existing buttons is a violation. A second row below would sink to about -34 degrees of pitch. |
| Clearance | Computed from the live bar geometry (`getControlsBarTopY()`), not from a constant. | Req 14. The old constant 0.79 gives only 0.07 m of clearance for the original bar. |
| Testability | Layout math lives in two pure functions, `computeFocusAnchor` and `computeFocusSize`. | Property-based tests can run without WebGL. |

## Audit baseline

| Item | Value |
|---|---|
| Audited snapshot | `vr_classroom.html` modified 10/30/2026 9:53:21 PM, 116,941 bytes, SHA-256 `274c9c2e061af67e38e7a752b995fdc1a43a439680e26682b8c8c6827e29204b`, 2,690 lines, **all CRLF** |
| Pristine reference | `git show HEAD:Teacher-Student-Android-App/app/src/main/assets/vr_classroom.html`, 85,314 bytes, SHA-256 `e2a0bdda3f11ea5b35a9316a334b6820b80bb438c410434b16f1247e5aeef255`, 2,009 lines, **LF only** |
| Branch / HEAD | `feature/vr-classroom-updates` at `bef8dc9` |
| Other modified files (baseline, not part of this feature) | `.idea/deploymentTargetSelector.xml`, `teacher_dashboard.html`, `StudentHomeActivity.java`, `StudentSessionActivity.java`, `TeacherDashboardActivity.java`, `Teacher-Web-Dashboard/dashboard.html`, `Teacher-Web-Dashboard/index.html`. `StudentSessionActivity.java` already contains a `setFocusActive` JavaScript bridge method and a key-forwarding hook. They belong to a different effort and stay untouched. |
| Frozen copy of the snapshot used for the audit | `%TEMP%\vrsnap\snapshot_9-53-21.html` (outside the repository) |

HEAD is the reference for "Protected_Code" and for "byte-exact". The task brief says the in-progress code was not present at first read, so every difference between HEAD and the snapshot is treated as part of the in-progress implementation and is judged against Requirements 1 to 17.

### Audit method

For each requirement, the verdict is one of:

- **NO CHANGE**: the snapshot already satisfies it. The Edit_Script reproduces the same text.
- **FIX**: the snapshot has the element but violates the requirement. The fix is specified below.
- **ADD**: the element is missing.
- **REVERT**: the snapshot changed Protected_Code or something outside Requirements 1 to 16. HEAD bytes are restored.

## Audit: hunk disposition

Every hunk of `diff(HEAD, snapshot)` has an ID. The Edit_Script self-check uses these IDs.

| ID | Where in the snapshot | What it does | Verdict | Why |
|---|---|---|---|---|
| H01 | head script, `new WebXRPolyfill({ ... cardboardConfig: { BUFFER_SCALE: 1.0 } })` and its log text | Changes Cardboard buffer scale | REVERT | Not in Requirements 1 to 16. VR rendering is Protected_Code (17.4). |
| H02 | `webrtc-video.tick`, after `generateMipmaps = false` | Sets sRGB encoding unconditionally, sets anisotropy | FIX | Req 4.4 says "WHILE the renderer output encoding is sRGB". The snapshot does not check the renderer. See G04. Anisotropy (4.3) is correct. |
| H03 | `webrtc-video.tick`, inside `loggedShareMetrics` block | Logs video size (4.5) and also logs the whiteboard canvas | FIX | The video log is correct (NO CHANGE). The whiteboard log runs only at share start, but Req 5.1 says "when the canvas is available". See G05. |
| H04 | head script, new component `focus-view-sync` | Calls `window.syncFocusTexture()` every tick | KEEP, extend | Additive. Extended in G07 to also call `window.syncFocusGeometry()`. |
| H05 | `vr-btn-click.init.doAction`, three new `else if` branches | Dispatches `toggleFocus` and `exitFocusView` | **REVERT** | Edits the existing component. Replaced by `focus-action` (G02). |
| H06 | `<div id="fs-focus-overlay">` and its children | 2D full-screen overlay with a second `<video>` and a second `<canvas>` | REVERT | Not required. Creates a second video element and canvas, which Req 11.3 forbids. |
| H07 | `<a-scene renderer="...antialias:true;...powerPreference:high-performance">` | Renderer attributes | REVERT | Protected (17.4). |
| H08 | `a-assets` canvases | `wb-canvas` 1200x800 to 2400x1350. Four existing button canvases 256 to 512. Three new canvases at 512. | REVERT / FIX | Req 5.4 forbids changing the whiteboard canvas. The existing `render*Canvas` functions draw in 256-pixel coordinates, so 512 canvases would show icons in the top-left quarter. New canvases return to 256 to match. See G09. |
| H09 | `#screen-expand-btn`, `#wb-expand-btn` markup | Expand icons as children of the panel containers | KEEP, extend | Correct placement and click target. Missing the `focus-action` attribute (G03). |
| H10 | `#vr-cursor` | `fuse: false`, new raycaster interval, new geometry, `gaze-progress` removed | **REVERT** | Removes the Fuse_Ring and the gaze fuse. Violates Req 16.5 and 17.4. |
| H11 | `#vr-camera-focus` and `#vr-focus-backdrop` inside `#main-camera` | Camera-locked focus plane with `depthTest:false` and an exit bar at the bottom | **REMOVE** | Violates Req 13.1 to 13.3 (camera-relative), 13.4 (width 1.85), 6.2 (depth test off), 6.4 (exit button location and label), 14, 15. Replaced by G01. |
| H12 | `#vr-hud-console` | Position, scale, rotation, size, order, colors and texts of the whole bar rewritten, six buttons | **REVERT** | Req 7.3: existing buttons, positions and handlers unchanged. Entry buttons are re-added additively (G08). |
| H13 | `SCENE_CONFIG` keys `panelScale`, `focusDistance`, `focusCenterY`, `focusWidth` | Config | NO CHANGE | Req 1.1 and 6.6. |
| H14 | `refreshPlaneTexture()` | Adds linear filter and no-mipmap settings to every button texture | REVERT | Changes a shared existing helper. |
| H15 | `drawVRButtonBg`, `drawVRBadge`, `drawVRLabels` and rewritten `renderMicCanvas`, `renderHandCanvas`, `renderFixScreenCanvas`, `renderLeaveCanvas` | Redesigns the existing buttons | REVERT | Req 7.3 and 17.4. |
| H16 | `renderFocusScreenCanvas`, `renderFocusBoardCanvas` | Entry button icons, but built on H15 helpers and on `selectedVRButtonIndex` | FIX | Rewritten in the style of `renderHandCanvas` (G09). |
| H17 | `renderExpandIconCanvas` | Draws the expand icon | FIX | Uses 512 coordinates. Rewritten for 256 (G09). |
| H18 | `initVRButtonCanvases` additions | Three calls | NO CHANGE | Calls are correct once the functions are replaced. |
| H19 | `VR_BUTTON_ACTIONS`, `selectedVRButtonIndex`, `navigateVRConsole`, `updateVRConsoleHighlights`, `triggerSelectedVRButton` | D-pad console navigation | REMOVE | Not in Requirements 1 to 16. |
| H20 | `executeVRClickOnElement` | Adds a `.clickable` fallback | REVERT | Protected input path. |
| H21 | `window.triggerVRClick` | Returns early with `exitFocusView()` for **any** click while focus is open, and adds a D-pad fallback | **REVERT** | Blocks Entry_Button switching (7.5), blocks the bar (7.7), and edits Protected input code. |
| H22 | `window.addEventListener('keydown', ...)` (existing listener) | Rewritten with shortcuts, `preventDefault`, and a changed key list | **REVERT** | Req 9.3: Escape must be one new listener, and existing listeners stay unedited. |
| H23 | `pollGamepad`, `onNativeKey`, `showInputHUD` style, touch/click `#fs-focus-overlay` exclusions, and comment edits ("Start gamepad poll", "Calibration debug flag", the `pixelToWorld` comment) | Input and comment changes | REVERT | Protected, and comment edits break byte-exactness. |
| H24 | Block `FULLSCREEN FOCUS VIEW ARCHITECTURE`: `enterFocusMode`, `exitFocusView`, `toggleFocus`, `syncFocusTexture`, `syncFsWhiteboard` | VR path and 2D path, `AndroidBridge.setFocusActive`, a **new `THREE.VideoTexture`** and a **new `THREE.CanvasTexture`** inside `syncFocusTexture` | **REPLACE** | Violates Req 11.3 (second textures), 13, 14, 15, 10.1 (HUD hidden, violates 7.7). Replaced by G06 to G07. |
| H25 | Escape handling | Inside the rewritten keydown listener (H22) | ADD | Needs its own listener (G10). |
| H26 | `updateClassroomPanels` | `baseScreenW`, `deltaW`, `dx`, `dy`, expand icon placement | KEEP (logic), FIX (bytes) | Logic satisfies Req 1 to 3 and 8.5. Comment lines containing existing non-ASCII bytes were edited, which violates Req 17.3. Comments are restored from HEAD (G11). |
| H27 | Line endings | CRLF on every line | FIX | Req 17.3 requires LF. HEAD is LF. |
| H28 | New non-ASCII bytes (bullet characters in bar text and mojibake sequences in the focus-block comment) | Inserted by the other writer | FIX | Req 17.3: insert ASCII only. They disappear with H12 and H24. |

## Audit: requirement by requirement

Evidence is from the frozen snapshot unless noted. "State A" means the earlier layout returned by the first workspace search (world-fixed `focus-container` at `0 1.9 -3.0`, `focus-dim-sphere` radius 35).

| Req | Verdict | Evidence and action |
|---|---|---|
| 1.1 | NO CHANGE | `SCENE_CONFIG.panelScale: 1.12` exists. |
| 1.2 to 1.5 | NO CHANGE | `updateClassroomPanels` computes `screenW = baseScreenW * panelScale` and the same for height and for the whiteboard. Attributes are written with `toFixed(2)`, so tests use a tolerance of 0.005 m. |
| 1.6 | NO CHANGE | Base sizes come from `SCENE_CONFIG.classroom` or from pixel math, never from the current attributes, and every write is absolute. Re-running gives identical values. |
| 2.1, 2.2 | NO CHANGE | Screen: content plane local x offset `dx = deltaW/2`, so the left edge is `dx - screenW/2 = -baseW/2` (unchanged). Whiteboard: `dx = -deltaW/2`, so the right edge is `dx + wbW/2 = baseW/2` (unchanged). |
| 2.3 | NO CHANGE | `dy = 0.2 * deltaH`. New top is `H/2 + 0.7*deltaH`, new bottom is `-H/2 - 0.3*deltaH`. |
| 2.4 | NO CHANGE (verify) | Follows from fixed inner edges. Measured numerically in the harness (P2). |
| 2.5 | NO CHANGE | Container rotation is still set from `pixelToWorld` only. |
| 3.1 to 3.5 | NO CHANGE | Back plates get `+0.16` and the same `dx, dy` center. Rounding of both values can differ by 0.01 m, which tests allow. |
| 4.1, 4.2 | NO CHANGE | HEAD already sets linear filters and `generateMipmaps = false`. |
| 4.3 | NO CHANGE | `anisotropy = renderer.capabilities.getMaxAnisotropy()`. |
| 4.4 | **FIX** | G04: set the color space only when the renderer output is sRGB. |
| 4.5 | NO CHANGE | `[SCREEN-RESOLUTION] Shared video resolution: WxH` logs once per share start (`loggedShareMetrics` resets in `resetTexture`). |
| 4.6 | NO CHANGE | `refreshWb`, `wbTexture` untouched in the snapshot. (H14 touches `refreshPlaneTexture`, which is reverted.) |
| 5.1 | **FIX** | G05: log on load, independent of any share. |
| 5.2, 5.3 | NO CHANGE (logic), moved | The 1600 threshold and message are correct. They move out of `webrtc-video` into `logWhiteboardCanvasResolution()`. |
| 5.4 | **FIX** | G09 (H08): restore `wb-canvas` to `width="1200" height="800"`. The drawing code scales stroke width by `wbCvs.width / 800`, so changing the canvas also changes stroke weight. With 1200 px the 5.2 warning will fire on every load, which is the intended signal. |
| 6.1 | **ADD / FIX** | Snapshot has a camera-locked plane and no sphere. G01 adds `#focus-container` and `#focus-dim-sphere`, all hidden. |
| 6.2 | **FIX** | Snapshot plane uses `depthTest:false`. The target uses `depthTest:true`, `transparent:false`, `opacity:1`, `side:double`, `render-order="9990"`. |
| 6.3 | **ADD** | No sphere in the snapshot. State A had radius 35 and opacity 0. Target: radius 10, `side:back`, color `#000000`, opacity 0.9 while hidden, `depthWrite:false`, no `class="clickable"`, no `vr-btn-click`, no `animation` attribute in the markup. |
| 6.4 | **FIX** | Exit button is at the bottom of a camera-locked plane with label "[B] CLICK OR PRESS [B] TO EXIT FULLSCREEN". Target: top-right corner of `#focus-plane`, label "X Exit". |
| 6.5, 17.5 | NO CHANGE (after G06) | Nothing runs at load except the `focus-view-sync` tick, which returns immediately while closed. The snapshot's `syncFocusTexture` does not return early when closed and sets `needsUpdate` on a hidden plane every frame. G06 adds the early return. |
| 6.6 | NO CHANGE | `focusWidth: 3.0` exists. |
| 7.1, 7.2 | **FIX** | The snapshot buttons exist but belong to a redesigned bar. G08 adds "Screen" and "Board" in the original style. |
| 7.3 | **REVERT** | H12. The bar block returns to the HEAD bytes. |
| 7.4 to 7.6 | **FIX** | `toggleFocus` semantics are right (enter, switch, exit). Dispatch must come from `focus-action` (G02), and `triggerVRClick` must not short-circuit (H21). |
| 7.7 | **FIX** | Snapshot hides `#vr-hud-console` in focus. Target leaves it visible. |
| 8.1, 8.2 | NO CHANGE | Both icons exist, are `class="clickable"` and carry `vr-btn-click`. |
| 8.3 | **FIX** | Dispatch via `focus-action` (G03). |
| 8.4 | NO CHANGE | The icons are children of the panel containers, so `visible=false` on the container hides them. |
| 8.5 | NO CHANGE | `updateClassroomPanels` sets icon position to `(dx + W/2 - 0.25, dy - H/2 + 0.25, 0.03)` on every run. |
| 9.1 | **FIX** | G02/G03: exit button dispatches through `focus-action`. |
| 9.2 to 9.4 | **FIX** | Escape is currently inside the rewritten keydown listener. G10 adds one new listener and H22 is reverted. |
| 9.5 | **FIX** | Replaced by G06 `exitFocusView`. |
| 10.1, 10.2 | NO CHANGE (logic) | Uses `setAttribute('visible', ...)` on `#screen-container` and `#whiteboard-container`. Kept in G06. |
| 10.3, 10.4 | NO CHANGE | Only `visible` is touched. `updateClassroomPanels` timers (300, 900, 1000, 2200 ms and on `enter-vr`) do not touch visibility. |
| 11.1, 11.2 | **FIX** | Identity is assigned, but the snapshot creates a fallback `THREE.VideoTexture` and `THREE.CanvasTexture`. G06 removes both fallbacks. |
| 11.3 | **FIX** | Same as above. |
| 11.4, 11.6 | NO CHANGE (logic) | The `focus-view-sync` tick re-syncs every frame. G06 only assigns when the reference changed. |
| 11.5 | NO CHANGE | The existing drawing and `refreshWb` code updates `wbTexture`, which is the same object. |
| 12.1 to 12.3 | **FIX** | Snapshot waiting color is `#0f172a` and there is no waiting text. G06/G01 use `#111827` and add `#focus-wait-text`. |
| 13.1, 13.2 | **FIX** | Snapshot is camera-locked. State A was fixed at world `0 1.9 -3.0` regardless of yaw. G06 adds `computeFocusAnchor` and places the container at entry. |
| 13.3 | **FIX** | Same. The container is a child of `a-scene` and is not updated after entry. |
| 13.4 | **FIX** | Width 1.85 in the snapshot. Target: `SCENE_CONFIG.focusWidth` (3.0). |
| 13.5 to 13.7 | **FIX** | The snapshot clamps height to 1.10. Target: `height = width / aspect`, 16:9 fallback for the screen, board aspect clamped to [1.0, 2.0]. |
| 13.8 | NO CHANGE (after G06) | Plane aspect equals source aspect, so the default UV mapping fills the plane with no bars. |
| 13.9 | **FIX** | Size is computed only at entry. G07 adds `syncFocusGeometry`. |
| 14 | **FIX** | The snapshot has no clearance logic in its VR path. State A used the constant 0.79. For the original bar (top edge at about 0.718 m) the required minimum bottom edge is 0.838 m. G06 computes it from the live bar. |
| 15.1, 15.2 | **ADD** | No sphere. State A put an `animation` attribute without `to` in the markup, which should not run at load. G06 attaches animations only on enter and exit. |
| 15.3 | **ADD** | The sphere is moved to the camera world position at entry. |
| 15.4 | **ADD** | No `clickable`, no `vr-btn-click`. |
| 15.5 | **ADD** | See G06 "Draw order". |
| 16.1 | NO CHANGE | All five new elements carry `vr-btn-click`. |
| 16.2 | NO CHANGE once H20/H21 are reverted | `executeVRClickOnElement` finds the element through `vr-btn-click` and emits `click`. |
| 16.3, 16.4 | **FIX** | The snapshot relies on per-element debounce inside `vr-btn-click`. G02 gives each logical action its own 350 ms debounce, shared by all elements that trigger it. |
| 16.5 | **REVERT** | H10 restores `cursor="fuse: true; fuseTimeout: 1200"` and `gaze-progress`. |
| 16.6 | NO CHANGE (parity) | See "Interpretation notes". |
| 17.1 | NO CHANGE | Only the VR_Page is changed by this feature. Verification files live under `.kiro/specs/vr-panel-focus-view/verification/`. |
| 17.2 | NO CHANGE | The Edit_Script writes one file. |
| 17.3 | **FIX** | H27, H28, G11. |
| 17.4 | **FIX** | H01, H05, H07, H10, H12, H14, H15, H19 to H23. |
| 17.6 | NO CHANGE (after G06) | |
| 18 | ADD | The harness and record (see "Verification approach"). |

### Interpretation notes

1. **Req 6.5 "create no canvas".** The three button icon canvases are static markup in `a-assets`, like the existing `cvs-btn-*` canvases. The Focus_Controller itself creates no canvas, video element or texture.
2. **Req 13.2 "face the camera".** The container is rotated by yaw and by a small pitch so that the plane normal points at the camera. Pitch only reduces how far the bottom edge drops, so the clearance check on `centerY - height/2` stays conservative.
3. **Req 16.6 "2D mouse hover and click".** In this page the reticle is the pointer, and `window click` calls `triggerVRClick()` under the reticle. New elements use the same events (`mouseenter`, `mouseleave`, `fusing`, `click`) and the same path as the existing buttons. No new mouse code is added.
4. **Req 15.1 and 6.3.** The markup opacity is 0.9 while the sphere is hidden. At entry the opacity is set to 0, the sphere is made visible, and it animates to 0.9.
5. **Req 8.1 "small".** Icons are 0.45 m wide at about 23.5 m, about 1.1 degrees. That is small for gaze fuse. The size stays as specified. It is listed as a usability risk, not changed.

## Architecture

```mermaid
flowchart TD
    subgraph Inputs["Existing input paths (unchanged)"]
        A[Cursor / fuse click on entity]
        B[Controller trigger: emit click on .clickable]
        C[window click / touch / keys / pad: triggerVRClick]
    end
    A --> E["entity 'click' event"]
    B --> E
    C -->|executeVRClickOnElement: closest vr-btn-click| E
    E --> V["vr-btn-click: hover, fusing, scale pulse (no focus actions)"]
    E --> F["focus-action component (new)"]
    F --> D["dispatchFocusAction(kind, target): 350 ms debounce per action"]
    D -->|entry or icon| T[toggleFocus]
    D -->|exit| X[exitFocusView]
    K["keydown Escape (new listener)"] --> X
    T --> N[enterFocusMode]
    N --> L["computeFocusAnchor / computeFocusSize (pure)"]
    N --> S["focus-container, focus-plane, focus-exit-btn, focus-dim-sphere"]
    TICK["focus-view-sync tick"] --> ST[syncFocusTexture]
    TICK --> SG[syncFocusGeometry]
```

### Components and entities

| Name | Kind | New or existing | Responsibility |
|---|---|---|---|
| `focus-container` | `a-entity`, child of `a-scene` | new (G01) | World-fixed root. Hidden by default. |
| `focus-plane` | `a-plane` with `focus-view-sync` | exists in snapshot, moved (G01) | Shows the Source_Texture. |
| `focus-wait-text` | `a-text`, child of `focus-plane` | new (G01) | Waiting_Look text. |
| `focus-exit-btn` | `a-plane`, child of `focus-container` | exists, moved (G01) | "X Exit" Click_Target. |
| `focus-dim-sphere` | `a-sphere`, child of `a-scene` | new (G01) | Backdrop. Radius 10. |
| `vr-btn-focus-screen`, `vr-btn-focus-board` | `a-plane` Entry_Buttons inside `#vr-hud-console` | exist, relocated (G08) | Entry points. |
| `screen-expand-btn`, `wb-expand-btn` | Expand_Icons | exist (G03) | Entry points on the panels. |
| `focus-view-sync` | A-Frame component | exists (H04), extended (G07) | Per-frame sync. |
| `focus-action` | A-Frame component | new (G02) | Connects `click` to `dispatchFocusAction`. |
| `vr-btn-click` | A-Frame component | existing, **unchanged** | Hover, fuse and click feedback. |

## Gaps and corrections (specification)

### G01. Scene entities: replace `#vr-camera-focus` with world-fixed focus entities

Remove from `#main-camera`: the whole `<a-entity id="vr-camera-focus">` block and the comment `<!-- VR Focus display is camera-locked inside #main-camera -->`. Insert immediately before `</a-scene>` (after `#vr-hud-console`):

```html
<!-- Focus view: Dim_Sphere (radius 10, centered on the camera at entry, not interactive) -->
<a-sphere id="focus-dim-sphere" radius="10" segments-width="24" segments-height="16"
  material="shader:flat; color:#000000; opacity:0.9; side:back; transparent:true; depthWrite:false"
  visible="false"></a-sphere>

<!-- Focus view: world-fixed container. Position and rotation are set once at entry. -->
<a-entity id="focus-container" position="0 1.9 -3" rotation="0 0 0" visible="false">
  <a-plane id="focus-plane" focus-view-sync position="0 0 0" width="3" height="1.688"
    material="shader:flat; color:#111827; opacity:1; transparent:false; side:double; depthTest:true"
    render-order="9990">
    <a-text id="focus-wait-text" value="Waiting for screen share..." align="center"
      position="0 0 0.01" width="3" color="#64748b" visible="false"></a-text>
  </a-plane>
  <a-plane id="focus-exit-btn" class="clickable" vr-btn-click="action: exit-focus"
    focus-action="kind: exit" position="1.35 0.96 0.03" width="0.48" height="0.28"
    material="shader:flat; color:#ef4444; opacity:0.95; side:double" render-order="9995">
    <a-text value="X Exit" align="center" position="0 0 0.01" width="1.8" color="#ffffff"></a-text>
  </a-plane>
</a-entity>
```

Notes:

- The sphere has no `animation` attribute in markup, so nothing animates at load (Req 6.5, 17.5).
- `focus-plane` keeps the id used by the existing `focus-view-sync` attribute, so no second plane is created.
- The initial exit button position matches the formula used at entry (`width/2 - 0.15`, `height/2 + 0.12`).
- **Draw order (Req 15.5).** The sphere is transparent, has `depthWrite:false` and `depthTest` on. The Focus_Plane (3 m), the exit button (3 m) and the Controls_Bar (about 3.1 m) are all nearer to the camera than the sphere's back faces (10 m). Wherever one of them covers a pixel it has already written depth (or is drawn after the sphere with a nearer depth), so the sphere fragment fails the depth test or is overdrawn, and those elements are not dimmed. The panorama (25 m) and the hidden panels are farther than the sphere, so the sphere blends 90% black over them. The harness verifies this by pixel sampling (bar pixels match the no-focus baseline, background pixels are at most 15% of the baseline brightness).
- **Hidden-but-raycastable guard.** A hidden container might still be hit by a raycaster that does not skip invisible objects. `dispatchFocusAction` ignores `exit` while closed and ignores `icon` actions while open, so a stray hit on a hidden element does nothing.

### G02. `focus-action` component and `dispatchFocusAction` (no edit to `vr-btn-click`)

Register next to `focus-view-sync` in the head script (inserted before `function createCapGradientTexture(`):

```js
// Connects click events of new focus elements to dispatchFocusAction (vr-btn-click stays unedited).
AFRAME.registerComponent('focus-action', {
  schema: { kind: { type: 'string' }, target: { type: 'string' } },
  init: function () {
    var d = this.data;
    var handler = function () {
      if (window.dispatchFocusAction) window.dispatchFocusAction(d.kind, d.target);
    };
    this.el.addEventListener('click', handler);
    // vr-btn-click stops propagation of clicks that start on a child, so listen on children too.
    var kids = this.el.querySelectorAll('*');
    for (var i = 0; i < kids.length; i++) kids[i].addEventListener('click', handler);
  }
});
```

In the main script, inside the focus block (G06):

```js
var FOCUS_DEBOUNCE_MS = 350;
var focusLastAccepted = {};

// kind: 'entry' | 'icon' | 'exit'; target: 'screen' | 'board' | ''
function dispatchFocusAction(kind, target) {
  var key = (kind === 'exit') ? 'exit-focus' : 'focus-' + target;
  if (kind === 'exit' && !activeFocusSource) return false;   // exit is inert while closed
  if (kind === 'icon' && activeFocusSource) return false;    // hidden icons are inert while open
  if ((kind === 'entry' || kind === 'icon') && target !== 'screen' && target !== 'board') return false;
  var now = Date.now();
  if (focusLastAccepted[key] && now - focusLastAccepted[key] < FOCUS_DEBOUNCE_MS) return false;
  focusLastAccepted[key] = now;
  if (kind === 'exit') exitFocusView(); else toggleFocus(target);
  return true;
}
window.dispatchFocusAction = dispatchFocusAction;
```

Why this satisfies Req 16.3 and 16.4: a single user action can emit `click` twice on the same element (the cursor's own click plus `window click` to `triggerVRClick` to `emit('click')`, or the controller `triggerdown` plus `setupControllerListeners`). Both reach the same `focus-action` listener within a few milliseconds, and the second is dropped by the 350 ms window. The window is per logical action (`focus-screen`, `focus-board`, `exit-focus`), so an Entry_Button and the matching Expand_Icon share it.

Revert H05: the three `else if (act === 'focus-screen' ...)` lines are removed from `vr-btn-click`. After the revert, `vr-btn-click` logs the unknown action and pulses the scale, which gives the same hover and fuse feedback as existing buttons.

### G03. Expand icons

Keep the snapshot markup for `#screen-expand-btn` and `#wb-expand-btn` (including `#screen-expand-tex` and `#wb-expand-tex`). Add one attribute to each:

- `#screen-expand-btn`: `focus-action="kind: icon; target: screen"`
- `#wb-expand-btn`: `focus-action="kind: icon; target: board"`

`updateClassroomPanels` already keeps them at the bottom-right corner of the resized panel (Req 8.5, NO CHANGE).

### G04. Screen texture color space (Req 4.4)

Replace the unconditional block added by H02 with a renderer check. The creation branch of `webrtc-video.tick` becomes:

```js
var sceneEl = document.querySelector('a-scene');
var rdr = sceneEl && sceneEl.renderer;
if (rdr) {
  if (THREE.sRGBEncoding && rdr.outputEncoding === THREE.sRGBEncoding) {
    this.videoTexture.encoding = THREE.sRGBEncoding;
  } else if (THREE.SRGBColorSpace && rdr.outputColorSpace === THREE.SRGBColorSpace) {
    this.videoTexture.colorSpace = THREE.SRGBColorSpace;
  }
  if (rdr.capabilities && rdr.capabilities.getMaxAnisotropy) {
    this.videoTexture.anisotropy = rdr.capabilities.getMaxAnisotropy();
  }
}
```

The share-start log line from H03 (`[SCREEN-RESOLUTION] Shared video resolution: WxH`) stays inside the existing `loggedShareMetrics` block. The two whiteboard lines are removed from that block (G05).

### G05. Whiteboard canvas resolution log (Req 5)

New function in the main script, run from a new `load` listener (the existing `load` handler is not edited):

```js
function logWhiteboardCanvasResolution() {
  var c = document.getElementById('wb-canvas');
  if (!c) return;
  console.log('[WHITEBOARD-RESOLUTION] Canvas resolution: ' + c.width + 'x' + c.height);
  if (c.width < 1600) {
    console.warn('[WHITEBOARD-WARNING] Whiteboard canvas width (' + c.width + 'px) is under 1600 px wide!');
  }
}
window.logWhiteboardCanvasResolution = logWhiteboardCanvasResolution;
window.addEventListener('load', logWhiteboardCanvasResolution);
```

With the restored 1200x800 canvas, the warning fires once per load. That is the behavior Req 5.2 asks for.

### G06. Focus controller: pure layout functions, enter, exit, toggle, texture sync

This block replaces the whole `FULLSCREEN FOCUS VIEW ARCHITECTURE` block (H24). It sits where the snapshot's block sits (after `pixelToWorld`, before `// Update panels on front wall ...`). ASCII only.

**State**

```js
var activeFocusSource = null;                 // null | 'screen' | 'board'
var focusState = { anchor: null, aspect: 0, hideTimer: null, refs: null, waitShown: null, syncedSource: null };
```

**Pure functions** (no DOM, no three.js; exposed as globals for tests)

```js
// Anchor: fixed world position and yaw, straight ahead of the camera yaw at entry.
// fwdX, fwdZ: camera forward direction projected on the horizontal plane (any length).
function computeFocusAnchor(camX, camZ, fwdX, fwdZ, distance) {
  var len = Math.sqrt(fwdX * fwdX + fwdZ * fwdZ);
  var fx = len > 1e-6 ? fwdX / len : 0;
  var fz = len > 1e-6 ? fwdZ / len : -1;      // looking straight up or down: fall back to -Z
  return { x: camX + fx * distance, z: camZ + fz * distance, yaw: Math.atan2(-fx, -fz) };
}

// Size and height. source: 'screen' | 'board'. rawAspect: width / height of the source, may be 0 or NaN.
function computeFocusSize(source, rawAspect, width, centerY, barTopY, clearance) {
  var a = (isFinite(rawAspect) && rawAspect > 0) ? rawAspect : (source === 'board' ? 1.5 : 16 / 9);
  if (source === 'board') a = Math.max(1.0, Math.min(2.0, a));
  var height = width / a;
  var minBottom = barTopY + clearance;
  var cy = centerY;
  if (cy - height / 2 < minBottom) cy = minBottom + height / 2;   // raise only, never lower
  return { aspect: a, width: width, height: height, centerY: cy,
           exitX: width / 2 - 0.15, exitY: height / 2 + 0.12 };
}
```

`yaw = atan2(-fx, -fz)` is the same convention as `rotY_deg` in `pixelToWorld`. With Euler order YXZ, a plane's +Z normal rotated by `yaw` points to `(sin yaw, 0, cos yaw) = (-fx, 0, -fz)`, which faces the camera.

**Impure helpers**

```js
function getControlsBarTopY() {
  var hud = document.getElementById('vr-hud-console');
  var THREE = AFRAME.THREE;
  if (!hud || !hud.object3D || !THREE) return 0.72;               // original bar top, about 0.718 m
  hud.object3D.updateMatrixWorld(true);
  var box = new THREE.Box3(), part = new THREE.Box3(), any = false;
  for (var i = 0; i < hud.children.length; i++) {
    var ch = hud.children[i];
    if (ch.tagName === 'A-PLANE' && !ch.classList.contains('clickable') && ch.object3D) {
      part.setFromObject(ch.object3D);                            // background and wing planes only
      if (!part.isEmpty()) { box.union(part); any = true; }
    }
  }
  return any ? box.max.y : 0.72;
}

function getFocusAspect(source) {
  if (source === 'screen') {
    var v = document.getElementById('teacher-video');
    return (v && v.videoWidth > 0 && v.videoHeight > 0) ? v.videoWidth / v.videoHeight : 0;
  }
  var c = document.getElementById('wb-canvas');
  return (c && c.width > 0 && c.height > 0) ? c.width / c.height : 0;
}

function getFocusRefs() {
  if (!focusState.refs) {
    focusState.refs = {
      cont: document.getElementById('focus-container'),
      plane: document.getElementById('focus-plane'),
      wait: document.getElementById('focus-wait-text'),
      exit: document.getElementById('focus-exit-btn'),
      dim: document.getElementById('focus-dim-sphere'),
      screenBoard: document.getElementById('screen-board'),
      sCont: document.getElementById('screen-container'),
      wCont: document.getElementById('whiteboard-container')
    };
  }
  return focusState.refs;
}
```

**Apply geometry** (used at entry, on switch, and when the aspect changes)

```js
function applyFocusSize(source, rawAspect) {
  var r = getFocusRefs(), a = focusState.anchor;
  if (!a || !r.cont || !r.plane) return;
  var cfg = SCENE_CONFIG || {};
  var size = computeFocusSize(source, rawAspect, cfg.focusWidth || 3.0, cfg.focusCenterY || 1.9,
                              getControlsBarTopY(), 0.12);
  r.plane.setAttribute('width', size.width);
  r.plane.setAttribute('height', size.height);
  var camY = a.camY;
  var pitch = Math.atan2(size.centerY - camY, cfg.focusDistance || 3.0);
  r.cont.setAttribute('position', { x: a.x, y: size.centerY, z: a.z });
  r.cont.setAttribute('rotation', { x: pitch * 180 / Math.PI, y: a.yaw * 180 / Math.PI, z: 0 });
  if (r.exit) r.exit.setAttribute('position', { x: size.exitX, y: size.exitY, z: 0.03 });
  focusState.aspect = size.aspect;
}
```

**Enter**

```js
function enterFocusMode(source) {
  if (source !== 'screen' && source !== 'board') return;
  var r = getFocusRefs();
  if (!r.cont || !r.plane) { console.warn('[FOCUS-VIEW] focus entities missing, not entering'); return; }
  var wasOpen = !!activeFocusSource;
  activeFocusSource = source;
  console.log('[FOCUS-VIEW] Entering focus mode for: ' + source);
  if (focusState.hideTimer) { clearTimeout(focusState.hideTimer); focusState.hideTimer = null; }

  if (!wasOpen) {
    // Entry only: fix the anchor and center the sphere. A target switch keeps both (Req 13.3).
    var cam = document.getElementById('main-camera'), THREE = AFRAME.THREE;
    var p = new THREE.Vector3(0, 1.65, 0), q = new THREE.Quaternion(), f = new THREE.Vector3(0, 0, -1);
    if (cam && cam.object3D) {
      cam.object3D.updateMatrixWorld(true);
      cam.object3D.getWorldPosition(p);
      cam.object3D.getWorldQuaternion(q);
      f.applyQuaternion(q);
    }
    var an = computeFocusAnchor(p.x, p.z, f.x, f.z, (SCENE_CONFIG && SCENE_CONFIG.focusDistance) || 3.0);
    an.camY = p.y;
    focusState.anchor = an;

    if (r.sCont) r.sCont.setAttribute('visible', 'false');   // Req 10.1; icons are children and hide with them
    if (r.wCont) r.wCont.setAttribute('visible', 'false');
    if (r.dim) {
      r.dim.removeAttribute('animation');
      r.dim.setAttribute('position', { x: p.x, y: p.y, z: p.z });   // Req 15.3
      r.dim.setAttribute('material', 'opacity', 0);
      r.dim.setAttribute('visible', 'true');
      r.dim.setAttribute('animation', 'property: material.opacity; from: 0; to: 0.9; dur: 250; easing: easeInOutQuad');
    }
    if (r.cont) r.cont.setAttribute('visible', 'true');
  }

  applyFocusSize(source, getFocusAspect(source));
  syncFocusTexture();
  renderFocusScreenCanvas();
  renderFocusBoardCanvas();
}
```

**Exit and toggle**

```js
function exitFocusView() {
  if (!activeFocusSource) return;
  console.log('[FOCUS-VIEW] Exiting focus mode');
  activeFocusSource = null;
  var r = getFocusRefs();
  if (r.cont) r.cont.setAttribute('visible', 'false');
  if (r.dim) {
    r.dim.removeAttribute('animation');
    r.dim.setAttribute('animation', 'property: material.opacity; to: 0; dur: 250; easing: easeInOutQuad');
    focusState.hideTimer = setTimeout(function () {
      focusState.hideTimer = null;
      if (!activeFocusSource && r.dim) r.dim.setAttribute('visible', 'false');
    }, 260);
  }
  if (r.sCont) r.sCont.setAttribute('visible', 'true');      // Req 10.2, 9.5
  if (r.wCont) r.wCont.setAttribute('visible', 'true');
  focusState.anchor = null;
  focusState.syncedSource = null;
  renderFocusScreenCanvas();
  renderFocusBoardCanvas();
}

function toggleFocus(source) {
  if (activeFocusSource === source) exitFocusView(); else enterFocusMode(source);
}
window.enterFocusMode = enterFocusMode;
window.exitFocusView = exitFocusView;
window.toggleFocus = toggleFocus;
```

The exit animation has no `from`, so it starts at the current opacity (Req 15.2). The 260 ms timer is cancelled on re-entry and re-checks `activeFocusSource`.

**Texture sync** (no extra textures; assign only when the reference changes)

```js
function syncFocusTexture() {
  if (!activeFocusSource) return;                              // closed: do nothing (Req 6.5)
  var r = getFocusRefs();
  var mesh = r.plane && r.plane.getObject3D('mesh');
  if (!mesh || !mesh.material) return;
  var mat = mesh.material, want = null;
  if (activeFocusSource === 'screen') {
    var sm = r.screenBoard && r.screenBoard.getObject3D('mesh');
    want = (sm && sm.material && sm.material.map) || null;     // same object as #screen-board (Req 11.1)
  } else {
    want = wbTexture || null;                                  // same object as the global (Req 11.2)
  }
  if (mat.map !== want || focusState.syncedSource !== activeFocusSource) {
    focusState.syncedSource = activeFocusSource;
    mat.map = want;
    // White when a texture is shown or for an empty board; #111827 is the Waiting_Look background.
    mat.color.set((want || activeFocusSource === 'board') ? 0xffffff : 0x111827);
    mat.opacity = 1.0;
    mat.transparent = false;
    mat.needsUpdate = true;
  }
  var showWait = (activeFocusSource === 'screen' && !want);
  if (r.wait && focusState.waitShown !== showWait) {
    focusState.waitShown = showWait;
    r.wait.setAttribute('visible', showWait);
  }
}
window.syncFocusTexture = syncFocusTexture;
```

The snapshot's per-frame `needsUpdate = true` is dropped here. It forced a program lookup every frame. The shared texture itself is refreshed by the existing `webrtc-video` tick (`videoTexture.needsUpdate`) and by `refreshWb`.

### G07. Per-frame geometry sync (Req 13.9)

```js
function syncFocusGeometry() {
  if (!activeFocusSource || !focusState.anchor) return;
  var a = getFocusAspect(activeFocusSource);
  var eff = computeFocusSize(activeFocusSource, a, 1, 0, 0, 0).aspect;   // effective (fallback or clamp) aspect
  if (Math.abs(eff - focusState.aspect) < 1e-4) return;
  applyFocusSize(activeFocusSource, a);
}
window.syncFocusGeometry = syncFocusGeometry;
```

The `focus-view-sync` component (H04) changes to:

```js
AFRAME.registerComponent('focus-view-sync', {
  tick: function () {
    try {
      if (window.syncFocusTexture) window.syncFocusTexture();
      if (window.syncFocusGeometry) window.syncFocusGeometry();
    } catch (e) {
      if (!window._focusSyncWarned) { window._focusSyncWarned = true; console.warn('[FOCUS-VIEW] sync error', e); }
    }
  }
});
```

### G08. Entry_Buttons in the Controls_Bar (additive)

Restore the `#vr-hud-console` block to the HEAD bytes (H12). Then insert, as the last children of that entity (after the `vr-btn-leave` button, before the closing `</a-entity>`), two wing background planes and two buttons. The whiteboard is on the left of the screen in the room, so Board is on the left and Screen on the right.

```html
    <!-- Focus view entries: wings added beside the original panel (original children are unchanged) -->
    <a-plane position="-1.45 0 -0.01" width="0.6" height="0.65" material="shader:flat; color:#0b1329; opacity:0.95"></a-plane>
    <a-plane position="1.45 0 -0.01" width="0.6" height="0.65" material="shader:flat; color:#0b1329; opacity:0.95"></a-plane>

    <!-- Button 5: VR Focus Board Button -->
    <a-plane id="vr-btn-focus-board" class="clickable" vr-btn-click="action: focus-board"
      focus-action="kind: entry; target: board" position="-1.45 -0.04 0.02" width="0.44" height="0.44"
      material="shader:flat; color:#1e293b; opacity:0.95">
      <a-plane id="vr-btn-focus-board-tex" width="0.40" height="0.40" position="0 0 0.005" material="shader:flat; transparent:true; src:#cvs-btn-focus-board"></a-plane>
      <a-text id="vr-txt-focus-board" value="BOARD" align="center" position="0 -0.15 0.01" width="1.8" color="#93c5fd"></a-text>
    </a-plane>

    <!-- Button 6: VR Focus Screen Button -->
    <a-plane id="vr-btn-focus-screen" class="clickable" vr-btn-click="action: focus-screen"
      focus-action="kind: entry; target: screen" position="1.45 -0.04 0.02" width="0.44" height="0.44"
      material="shader:flat; color:#1e293b; opacity:0.95">
      <a-plane id="vr-btn-focus-screen-tex" width="0.40" height="0.40" position="0 0 0.005" material="shader:flat; transparent:true; src:#cvs-btn-focus-screen"></a-plane>
      <a-text id="vr-txt-focus-screen" value="SCREEN" align="center" position="0 -0.15 0.01" width="1.8" color="#93c5fd"></a-text>
    </a-plane>
```

Geometry check: the original panel spans x from -1.15 to 1.15. Each wing spans 1.15 to 1.75 and holds a 0.44 m button centered at 1.45, so it fits with 0.08 m margins. Wings have the same height and y as the original panel, so the bar top edge is unchanged. At the bar scale 0.9 and distance 3 m, the outer button sits at about 23 degrees of azimuth, inside a normal field of view.

Rejected alternatives: moving existing buttons (violates 7.3), a second row (bar bottom at about -34 degrees of pitch from eye level), and widening the original background plane (edits an existing element).

### G09. Canvases and icon renderers

`a-assets`:

- `wb-canvas`: restore `width="1200" height="800"` (Req 5.4).
- `cvs-btn-mic`, `cvs-btn-hand`, `cvs-btn-screen`, `cvs-btn-leave`: restore `width="256" height="256"` (HEAD bytes).
- Keep three new canvases after `cvs-btn-leave`, all `width="256" height="256"`, same inline style as the others: `cvs-btn-focus-screen`, `cvs-btn-focus-board`, `cvs-icon-expand`.

Replace `renderFocusScreenCanvas`, `renderFocusBoardCanvas`, `renderExpandIconCanvas` with 256-pixel versions in the style of `renderHandCanvas` (same `roundRect(ctx, 12, 12, 232, 232, 40)` background, 8 px white stroke, label at y 196, sub-label at y 226). Active entry buttons use the blue fill `rgba(59, 130, 246, 0.95)`; inactive use `rgba(30, 41, 59, 0.95)`. Example:

```js
function renderFocusScreenCanvas() {
  var cvs = document.getElementById('cvs-btn-focus-screen');
  if (!cvs) return;
  var ctx = cvs.getContext('2d');
  ctx.clearRect(0, 0, 256, 256);
  ctx.fillStyle = activeFocusSource === 'screen' ? 'rgba(59, 130, 246, 0.95)' : 'rgba(30, 41, 59, 0.95)';
  roundRect(ctx, 12, 12, 232, 232, 40);
  ctx.fill();
  ctx.strokeStyle = '#ffffff'; ctx.lineWidth = 8; ctx.lineCap = 'round'; ctx.lineJoin = 'round';
  roundRect(ctx, 80, 65, 96, 68, 10); ctx.stroke();                      // monitor
  ctx.beginPath();
  ctx.moveTo(96, 81); ctx.lineTo(112, 81); ctx.moveTo(96, 81); ctx.lineTo(96, 97);        // expand arrows
  ctx.moveTo(160, 117); ctx.lineTo(144, 117); ctx.moveTo(160, 117); ctx.lineTo(160, 101);
  ctx.stroke();
  ctx.fillStyle = '#ffffff'; ctx.font = 'bold 24px sans-serif'; ctx.textAlign = 'center';
  ctx.fillText('SCREEN', 128, 196);
  ctx.font = '16px sans-serif';
  ctx.fillText(activeFocusSource === 'screen' ? 'Exit focus' : 'Expand view', 128, 226);
  refreshPlaneTexture('vr-btn-focus-screen-tex', 'cvs-btn-focus-screen');
}
```

`renderFocusBoardCanvas` is the same with the whiteboard outline (`roundRect(ctx, 76, 68, 104, 62, 8)`), label `BOARD`, and `activeFocusSource === 'board'`. `renderExpandIconCanvas` draws the four corner arrows with `lineWidth = 14` on a `rgba(30, 41, 59, 0.95)` rounded square and then calls `refreshPlaneTexture('screen-expand-tex', 'cvs-icon-expand')` and `refreshPlaneTexture('wb-expand-tex', 'cvs-icon-expand')`. `initVRButtonCanvases` keeps the three added calls (H18). `refreshPlaneTexture` itself returns to HEAD (H14).

### G10. Escape listener (Req 9.2 to 9.4)

A new, separate listener placed right after `window.toggleFocus = toggleFocus;`:

```js
window.addEventListener('keydown', function (e) {
  if ((e.key === 'Escape' || e.keyCode === 27) && activeFocusSource) exitFocusView();
});
```

It takes no action while closed and does not call `preventDefault`. The existing keydown listener returns to HEAD (H22). `Escape` is not in the existing `VR_CLICK_KEYS`, so it never triggers a click.

### G11. Byte-exactness

- Line endings: convert every CRLF to LF. The final file must contain no `\r`.
- `updateClassroomPanels`: keep the snapshot logic (H26) but restore the HEAD comment lines that contain existing non-ASCII bytes:
  - `// 1. SCREEN SHARE panel on projector screen (panorama px x 248...415, y 100...250, center: px 331.5, py 175.0)` and the following `// Configured 10.11 x 9.31 m at r=25`
  - `// 2. WHITEBOARD panel on left whiteboard (panorama px x 130...248, y 148...252, ...)` and `// Configured 7.17 x 6.34 m at r=25`
  
  (Elided characters are the multi-byte sequences already in HEAD. The script copies these lines from the HEAD blob rather than retyping them.)
- All inserted text is ASCII. The check in the Edit_Script is `[b for b in output if b > 127] == [b for b in head if b > 127]`, which proves that every existing non-ASCII byte is preserved in order and no new one was added.

## Data models

`SCENE_CONFIG` (existing object, keys already present in the snapshot, NO CHANGE):

```js
SCENE_CONFIG = { panelScale: 1.12, focusDistance: 3.0, focusCenterY: 1.9, focusWidth: 3.0, /* existing keys */ };
```

Runtime state (new, main script): `activeFocusSource`, `focusState` (`anchor {x, z, yaw, camY}`, `aspect`, `hideTimer`, `refs`, `waitShown`, `syncedSource`), `focusLastAccepted` (action key to last accepted time in ms).

DOM contract (ids that tests and code rely on): `screen-container`, `whiteboard-container`, `screen-board`, `wb-plane`, `screen-back`, `wb-back`, `screen-expand-btn`, `wb-expand-btn`, `focus-container`, `focus-plane`, `focus-wait-text`, `focus-exit-btn`, `focus-dim-sphere`, `vr-hud-console`, `vr-btn-focus-screen`, `vr-btn-focus-board`, `teacher-video`, `wb-canvas`, `main-camera`, `vr-cursor`.

## Error handling

| Situation | Behavior |
|---|---|
| `enterFocusMode` called with an unknown source | Returns without side effects. |
| `#focus-container` or `#focus-plane` missing | `enterFocusMode` warns and returns before it hides any panel, so the classroom is never left without both the panels and the focus view. The harness smoke test asserts all ids exist. |
| `#vr-hud-console` missing or has no plane children | `getControlsBarTopY()` returns 0.72, the top edge of the original bar. |
| Video size unknown, zero or NaN | `computeFocusSize` uses 16:9 for the screen and 1.5 for the board. |
| Camera looking straight up or down | `computeFocusAnchor` falls back to the -Z direction. |
| `exit` while closed, `icon` while open, unknown target | `dispatchFocusAction` returns false and does not consume the debounce window. |
| Exception during the per-frame sync | Caught in `focus-view-sync`, warned once, rendering continues. |
| Fast exit then re-entry | The hide timer is cleared on entry. The timer callback re-checks `activeFocusSource`. |
| Texture replaced or disposed by the share code | The next tick sees `mat.map !== want` and reassigns. |

## Correctness Properties

*A property is a characteristic or behavior that should hold true across all valid executions of a system-essentially, a formal statement about what the system should do. Properties serve as the bridge between human-readable specifications and machine-verifiable correctness guarantees.*

Property reflection: 1.2 to 1.5 and 3.1 to 3.4 are the same size relation with different offsets, so they are combined in Property 1 together with idempotence (1.6). 2.1 to 2.5, 3.5 and 8.5 all describe geometry relations for the same input (panelScale), so they are combined in Property 2. 4.1 to 4.5 share one setup (create the Screen_Texture under a given renderer) and form Property 3. 13.4 to 13.9 and 14.1 to 14.2 are all outputs of `computeFocusSize`, so they form Property 5. 11 and 12 share the same observable (what map the Focus_Plane holds) and form Property 7. 7.4 to 7.6, 8.3, 8.4, 9.1, 9.2 and 9.4 are transitions of one state machine and form Property 8. 9.5, 10 and 17.6 are the same round-trip and form Property 9. 15.3 is folded into Property 6 because it uses the same generated camera pose. Criteria classified as SMOKE, EXAMPLE or INTEGRATION in the prework (1.1, 4.6, 5.4, 6.x, 7.1 to 7.3, 7.7, 8.1, 8.2, 9.3, 11.5, 13.8 visual check, 14.3, 15.1, 15.2, 15.4, 15.5, 16.1, 16.2, 16.5, 16.6, 18.x) are covered by example tests and the verification record, not by properties.

### Property 1: Panel sizes follow panelScale and the Panel_Scaler is idempotent

*For any* `panelScale` s in [1.0, 2.0], after `updateClassroomPanels()` the content planes have width and height equal to the base size times s (within 0.005 m), each Back_Plate is 0.16 m (within 0.01 m) larger than its content plane in both dimensions, and running `updateClassroomPanels()` a second time leaves every panel, back plate and icon attribute unchanged.

**Validates: Requirements 1.2, 1.3, 1.4, 1.5, 1.6, 3.1, 3.2, 3.3, 3.4**

### Property 2: Inner edges stay fixed, growth is 70/30, panels never overlap

*For any* `panelScale` s in [1.0, 2.0], compared with the layout at s = 1.0: the Screen_Panel left edge and the Whiteboard_Panel right edge are at the same world positions (within 1 mm), the top edge of each panel rises by 0.7 times the height increase and the bottom edge drops by 0.3 times the height increase, each container rotation is unchanged, each Back_Plate is centered on its content plane, each Expand_Icon sits at the bottom-right corner of its resized panel, and the world horizontal extents of the two panels do not overlap.

**Validates: Requirements 2.1, 2.2, 2.3, 2.4, 2.5, 3.5, 8.5**

### Property 3: Screen_Texture quality depends only on the renderer

*For any* renderer configuration (output encoding in {sRGB, linear} and max anisotropy in [1, 16]) and any number of texture replacements through `resetTexture()`, every created Screen_Texture has linear min and mag filters, mipmap generation disabled, anisotropy equal to the renderer maximum, sRGB color space if and only if the renderer output is sRGB, and each share start logs the video width and height that `#teacher-video` reports.

**Validates: Requirements 4.1, 4.2, 4.3, 4.4, 4.5**

### Property 4: Whiteboard canvas warning threshold

*For any* whiteboard canvas width w in [200, 4000], `logWhiteboardCanvasResolution()` logs the width and height, and emits a warning that contains w if and only if w < 1600.

**Validates: Requirements 5.1, 5.2, 5.3**

### Property 5: Focus_Plane size and clearance

*For any* source in {screen, board}, any raw aspect ratio (including zero, NaN and extreme values), any bar top height and the configured Focus_Width, `computeFocusSize` returns a width equal to Focus_Width, a height equal to width divided by the effective aspect (16:9 fallback for the screen, 1.5 fallback and clamp to [1.0, 2.0] for the board), a bottom edge `centerY - height/2` of at least `barTopY + 0.12`, and a center that is never lower than the configured Focus_Center_Y.

**Validates: Requirements 13.4, 13.5, 13.6, 13.7, 13.8, 13.9, 14.1, 14.2**

### Property 6: Anchor is straight ahead at the configured distance and stays fixed

*For any* camera world position, camera yaw and pitch, entering Focus_View places `#focus-container` at horizontal distance Focus_Distance from the camera along the camera yaw, with a plane normal whose horizontal part points back at the camera. `#focus-dim-sphere` is centered on the camera position at entry. After any later camera translation or rotation while Focus_View stays open, the container world position and rotation are unchanged. Switching the Focus_Target keeps the same horizontal position and yaw.

**Validates: Requirements 13.1, 13.2, 13.3, 15.3**

### Property 7: The Focus_Plane shows the source texture object

*For any* sequence of source changes (`testShare` modes, `resetTexture()`, share end, whiteboard redraw and `refreshWb()`) while Focus_View is open, one rendered frame after each change `#focus-plane` material `map` is the identical object as the `#screen-board` material `map` (screen) or `wbTexture` (board). When the screen has no `map`, the plane `map` is null, its color is `#111827` and `#focus-wait-text` is visible. Throughout the sequence no `THREE.VideoTexture`, `THREE.CanvasTexture`, `<video>` or `<canvas>` is constructed by the focus code.

**Validates: Requirements 11.1, 11.2, 11.3, 11.4, 11.6, 12.1, 12.2, 12.3**

### Property 8: Focus state machine

*For any* sequence of activations from {Entry Screen, Entry Board, Icon Screen, Icon Board, Exit button, Escape} separated by at least 350 ms, the Focus_Target after each step equals the reference model: an Entry for the closed state opens that target, an Entry for a different target switches, an Entry for the active target closes, an Icon opens only while closed, the Exit button and Escape close only while open (and do nothing while closed). While open, both Real_Panels and both Expand_Icons are not visible, and `#vr-hud-console` stays visible.

**Validates: Requirements 7.4, 7.5, 7.6, 7.7, 8.3, 8.4, 9.1, 9.2, 9.4**

### Property 9: Entering and leaving focus restores the classroom

*For any* panelScale and any sequence of enter, switch and exit operations that ends closed, after the sphere fade completes the position, rotation, scale, width, height and visibility of `#screen-container`, `#whiteboard-container` and their children equal the values recorded before the first entry, and `#focus-container`, `#focus-exit-btn` and `#focus-dim-sphere` are hidden. While the view is open, only the `visible` flag of the two containers differs from the recorded values.

**Validates: Requirements 9.5, 10.1, 10.2, 10.3, 10.4, 17.6**

### Property 10: One action per burst

*For any* burst of N >= 1 activations of the same logical action, arriving through any mix of the cursor click, the controller trigger and `window click` through `triggerVRClick`, with all arrivals inside 350 ms, the Focus_Target changes exactly once. A later activation at least 350 ms after the accepted one is accepted.

**Validates: Requirements 16.3, 16.4**

### Property 11: Edit_Script is byte-exact and convergent

*For any* starting file in {the HEAD blob, the audited snapshot, a previous script output}, the Edit_Script output is the same byte sequence. The output contains no `\r`, its non-ASCII byte sequence equals that of HEAD, and the lines of HEAD outside the whitelisted regions (G01 to G10, the `updateClassroomPanels` code lines of H26, and the `SCENE_CONFIG` keys) appear in the output unchanged and in order.

**Validates: Requirements 17.1, 17.2, 17.3, 17.4**

## Testing strategy

### Dual approach

- **Property tests** (Python, Hypothesis, minimum 100 iterations each) cover Properties 1 to 11. Pure-function properties (5, and the math part of 6) call `computeFocusAnchor` and `computeFocusSize` through `page.evaluate`; they need no rendering. Browser properties drive the real page through Playwright.
- **Example tests** cover SMOKE, EXAMPLE and INTEGRATION items from the prework: entity existence and initial hidden state, the unchanged existing buttons (serialized attributes compared with HEAD), fade samples at 0, 125 and 300 ms, pixel sampling for draw order, simulated gaze event order, and the no-op load check.
- Each property test carries the tag **Feature: vr-panel-focus-view, Property N: <property text>**.
- Time: the harness replaces `Date.now` with a controllable clock through an init script, so the 350 ms spacing in Properties 8 and 10 costs no wall time. Fade tests use real time.

### Test list

| Test | Type | Covers |
|---|---|---|
| `test_panel_scale_sizes_and_idempotence` | PBT | Property 1 |
| `test_panel_geometry_invariants` | PBT | Property 2 |
| `test_screen_texture_quality` | PBT | Property 3 |
| `test_wb_resolution_warning` | PBT | Property 4 |
| `test_focus_size_and_clearance` | PBT (pure) | Property 5 |
| `test_focus_anchor_world_fixed` | PBT | Property 6 |
| `test_focus_texture_identity` | PBT (sequences) | Property 7 |
| `test_focus_state_machine` | PBT (stateful) | Property 8 |
| `test_enter_exit_restores_classroom` | PBT (sequences) | Property 9 |
| `test_burst_single_action` | PBT | Property 10 |
| `test_edit_script_convergence` | PBT (3 starting files) | Property 11 |
| `test_initial_state_and_no_load_actions` | SMOKE | 6.1 to 6.6, 17.5 |
| `test_existing_controls_unchanged` | EXAMPLE | 7.3 (attributes of mic, hand, screen, leave buttons equal HEAD) |
| `test_dim_sphere_fade` | EXAMPLE | 15.1, 15.2, 15.4 |
| `test_draw_order_pixels` | EXAMPLE | 15.5, 14.3 |
| `test_gaze_event_order_exit` | EXAMPLE | 16.2, 16.5, 18.7 |
| `test_mouse_path_2d` | EXAMPLE | 16.6 |

## Verification approach

All tooling lives in `.kiro/specs/vr-panel-focus-view/verification/` so that no product file other than the VR_Page is edited (Req 17.1).

### 1. Environment

1. **Local static server** serving the assets directory only, bound to loopback: `python -m http.server 8765 --bind 127.0.0.1 --directory "Teacher-Student-Android-App/app/src/main/assets"`. The page URL is `http://127.0.0.1:8765/vr_classroom.html` **without** `?test=1` (the built-in AUTOTEST sequence would run `testShare` by itself).
2. **Headless Chromium with WebGL** through Playwright for Python using the installed Chrome (`channel="chrome"`, no browser download). Launch arguments: `--headless=new --use-gl=angle --use-angle=swiftshader --enable-unsafe-swiftshader --ignore-gpu-blocklist --enable-webgl --autoplay-policy=no-user-gesture-required --mute-audio`. Install: `pip install playwright hypothesis`. The first test asserts `scene.renderer` exists and that `renderer.getContext()` is a WebGL context, so a software-rendering failure is caught immediately.
3. **CDN scripts stubbed in the harness only** (`page.route`; the VR_Page is never edited for tests):
   - `https://meet.jit.si/libs/lib-jitsi-meet.min.js`, `https://alpha.jitsi.net/libs/lib-jitsi-meet.min.js` and `https://meet.jit.si/config.js`: a stub defining `window.JitsiMeetJS` with `init`, `createLocalTracks` (resolves to `[]`), a `JitsiConnection` constructor with `addEventListener` and `connect` no-ops, and empty `events.connection` and `events.conference` maps.
   - `https://www.gstatic.com/firebasejs/8.10.1/firebase-app.js` and `firebase-database.js`: a stub defining `window.firebase` with `apps`, `initializeApp`, and `database().ref()` returning an object with no-op `on`, `off`, `once`, `push`, `set`, `remove`, `child`. The page calls `firebase.apps.length`, `firebase.initializeApp` and `firebase.database()` at load.
   - `https://fonts.googleapis.com/...`: empty CSS.
   - `https://aframe.io/releases/1.4.2/aframe.min.js` is **not stubbed**. It is served unchanged, either from the network or from a vendored copy (`npm pack aframe@1.4.2`) when offline, so the tests run against real A-Frame.
   - Any other external request is aborted and recorded.
4. **Fake share**: the existing `window.testShare('landscape' | 'portrait' | 'square')` creates a canvas stream and plays it in `#teacher-video`. Tests wait until `#teacher-video.videoWidth > 0` and `#screen-board` has a `map`.
5. **Whiteboard**: `wbTexture` exists after `refreshWb` (about 800 ms after load). Tests draw on `#wb-canvas` and call `refreshWb()` to simulate remote strokes.
6. **Simulated gaze**: `entity.emit('mouseenter')`, then `emit('fusing')`, then `emit('click')` (Req 18.7). A second, more realistic path rotates the camera through `look-controls` (`yawObject`, `pitchObject`) until the reticle's raycaster intersects the target and then dispatches a `MouseEvent('click')` on `window`, which goes through `triggerVRClick`.

### 2. The Edit_Script (`edit_focus.py`)

Byte-exact, latin-1, idempotent. It builds the target from the HEAD blob.

1. **Read**: `head = subprocess.check_output(['git','show','HEAD:Teacher-Student-Android-App/app/src/main/assets/vr_classroom.html']).decode('latin-1')`. Read the current file as bytes and decode with `latin-1` (every byte value maps to one character, so no byte changes on write).
2. **Preconditions**: the SHA-256 of the current file must equal the audited snapshot hash `274c9c2e...`, the HEAD hash, or the hash of the script's own previous output (recorded in `verification/backups/last-output.sha256`), or `--force` must be given. Otherwise it stops and prints "file changed since audit, re-run the audit". It also stops when the file's modification time changed during the run (a second writer is active). Before writing, it copies the current bytes to `verification/backups/vr_classroom.<sha8>.bak` (not into the assets directory, so the backup is not packaged into the APK).
3. **Operations**: a list of `Op(id, anchor, mode, text)` applied to `head` in order. Each anchor must occur exactly once in the text being edited (`assert text.count(anchor) == 1`). Modes: `insert_before`, `insert_after`, `replace`. All inserted text is ASCII (asserted per op with `text.isascii()`).

   | Op | Anchor in HEAD | Mode | Content |
   |---|---|---|---|
   | D01 | `this.videoTexture.generateMipmaps = false;` | insert_after | G04 block |
   | D02 | `this.loggedShareMetrics = true;` | insert_after | `console.log('[SCREEN-RESOLUTION] ...')` line |
   | D03 | `    function createCapGradientTexture(` | insert_before | `focus-view-sync` and `focus-action` components (G02, G07) |
   | D04 | the `cvs-btn-leave` canvas line | insert_after | three 256 canvases (G09) |
   | D05 | `<a-text value="TEACHER'S SCREEN" ...>` and `<a-text value="WHITEBOARD" ...>` lines | insert_after | expand icons with `focus-action` (G03) |
   | D06 | end of the `vr-btn-leave` button, before `</a-entity>` of `#vr-hud-console` | insert_after | wings and entry buttons (G08) |
   | D07 | `</a-scene>` | insert_before | sphere and container (G01) |
   | D08 | `var SCENE_CONFIG = {` | insert_after | four keys |
   | D09 | `function initVRButtonCanvases() {` | insert_before / insert_after `renderHandCanvas();` | render functions and three calls (G09) |
   | D10 | `// Update panels on front wall according to panorama pixel mapping` | insert_before | focus block, Escape listener, whiteboard log (G02 to G07, G10, G05) |
   | D11 | four `var screenW`, `screenH`, `wbW`, `wbH` lines and the `setAttribute` lines inside `updateClassroomPanels` | replace / insert_after | the snapshot's `updateClassroomPanels` code (H26) with HEAD comments left untouched |

4. **Normalization**: output uses LF only.
5. **Post-conditions (all asserted before writing)**:
   - `'\r' not in out`
   - `[b for b in out.encode('latin-1') if b > 127] == [b for b in head.encode('latin-1') if b > 127]`
   - every protected function body (`vr-btn-click`, `executeVRClickOnElement`, `triggerVRClick`, the existing `keydown`, `pollGamepad`, `onNativeKey`, `refreshPlaneTexture`, `renderMicCanvas`, `renderHandCanvas`, `renderFixScreenCanvas`, `renderLeaveCanvas`, `refreshWb`, the whiteboard drawing code, Firebase and Jitsi code, `#vr-cursor`, `#vr-hud-console` original children) appears in the output byte-identical to HEAD
   - running the script again on its own output returns the same bytes
6. **Write**: `open(path, 'wb').write(out.encode('latin-1'))`. `--dry-run` writes to a temp path instead.
7. **Audit self-check**: prints `diff(snapshot, output)` grouped by the hunk IDs in this document. A hunk of the snapshot that this design marks NO CHANGE or KEEP and that differs from the output is reported as a discrepancy.

### 3. Evidence produced by the run (`evidence/verification-record.md`)

| Req | Evidence |
|---|---|
| 18.1 | For `testShare('landscape')`: panel sizes and world left/right edge positions of both Real_Panels at `panelScale` 1.0 ("before") and 1.12 ("after"), and the measured gap between the Screen_Panel left edge and the Whiteboard_Panel right edge, which must be positive. |
| 18.2 | Focus_Plane width and height after entering the Screen_Panel focus (about 3.0 m by 1.69 m for a 16:9 share). |
| 18.3 | `focusPlane.material.map === screenBoard.material.map` printed as `true`. |
| 18.4 | Bar top edge, Focus_Plane bottom edge and their difference (at least 0.12 m), for aspects 16:9, 4:3, 1:1 and 9:16. |
| 18.5 | Position, rotation and size of both Real_Panels before entry and after exit, with an equality verdict. |
| 18.6 | Entering the Whiteboard_Panel focus: `focusPlane.material.map === wbTexture` printed as `true`, then exit with an Escape `keydown`. |
| 18.7 | Console trace of `mouseenter`, `fusing`, `click` on `#focus-exit-btn` followed by `[FOCUS-VIEW] Exiting focus mode`. |
| 18.8 | `git status --short` and `git diff --stat` captured before and after the script. |
| 18.9 | Statement that the screen-share code, whiteboard code, Firebase code, Jitsi code and all Java and Kotlin files have no edits from this feature, backed by the byte-identity assertions of the script and by SHA-256 hashes of all baseline-modified files taken before and after the run. The baseline list of pre-existing uncommitted files is the table in "Audit baseline". |
| 18.10 | List of what was not verified (below). |

### 4. Not verifiable in this environment (reported in the record)

- Real headset stereoscopic rendering with the Cardboard polyfill, and fuse timing on a phone in a headset.
- Android WebView behavior (`appassets.androidplatform.net`), hardware Back key, and `AndroidBridge` calls.
- Physical Bluetooth controllers and gamepads (only synthesized events are tested).
- Long taps on a phone, where `touchstart` and the following `click` can be more than 350 ms apart. This already affects the existing buttons and is not changed here.
- GPU-specific rendering. SwiftShader is used, so color and anisotropy are checked through the three.js properties, not visually.

## Open decisions

The design takes the default stated in each item. Each default is reversible. Items 1 to 3 and 5 need an answer from the user before task 13.1 writes the real file.

1. **Other writer on `vr_classroom.html`.** Another process edited the file while this spec was written (106,570 to 116,941 bytes). The Edit_Script rebuilds the file from HEAD and discards everything that process added (hunks H01, H05 to H07, H10 to H12, H14, H15, H19 to H24). Default: the script backs up the current bytes first and the owner of the other writer stops it before task 13.1. Needed from the user: confirmation that nothing outside Requirements 1 to 16 must be kept. If the camera-locked or 2D-overlay approach is wanted, Requirements 6, 13, 15 and 17 must change first.
2. **Restoring the gaze fuse.** The snapshot set `fuse: false` on `#vr-cursor` and removed `gaze-progress` (H10). The design restores `cursor="fuse: true; fuseTimeout: 1200"` and the Fuse_Ring because Req 16.5 and 17.4 require the existing fuse behavior. Needed from the user: confirm the restore, or ask for fuse off as a separate requirement.
3. **Wings placement of the Screen and Board buttons.** Default (G08): two wing planes appended inside `#vr-hud-console` at x = -1.45 (Board) and x = +1.45 (Screen), beside the original panel (x from -1.15 to 1.15), so no existing child moves and the bar top edge stays at about 0.718 m. Rejected: moving existing buttons (violates 7.3), a second row (about -34 degrees of pitch), widening the original background (edits an existing element). Needed from the user: confirm the placement and the Board-left, Screen-right order.
4. **Portrait share height and small Expand_Icon size.** Req 13.5 sets the height to width / aspect with no cap, so a 9:16 share gives a plane about 5.3 m tall whose center is raised to about 3.5 m by the clearance rule. The 0.45 m Expand_Icons at about 23.5 m are about 1.1 degrees wide, which is hard to hit by gaze. Default: both follow the requirements as written and the Entry_Buttons are the reliable path. A height cap or a larger icon is a new requirement. Needed from the user: accept both, or add the requirements.
5. **Hash precondition set.** The user asked for a precondition on the audited snapshot hash `274c9c2e...`. The design allows three hashes: the audited snapshot, the HEAD blob `e2a0bdda...` and the script's own previous output. The last two are needed for Property 11 (convergence from three starting files) and for re-runs. `--force` bypasses the check. Task 13.1 stops and returns to the user if the real file matches none of the three. A second check compares `(size, mtime_ns, sha256)` at the start and again immediately before the write. Needed from the user: accept the three-hash set, or restrict it to the snapshot hash only (Property 11 then runs only on dry-run copies).

## Other known risks

1. **Android hardware Back.** The dirty `StudentSessionActivity.java` has a `setFocusActive` bridge. This feature does not call it, because Java files are out of scope. Hardware Back will not exit the focus view.
2. **Warning on every load.** With `wb-canvas` at 1200x800, `[WHITEBOARD-WARNING]` is logged on each load by design (Req 5.2).
