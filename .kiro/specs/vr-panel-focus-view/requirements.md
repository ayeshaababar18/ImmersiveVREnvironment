# Requirements Document

## Introduction

This feature improves the readability of the two content panels in the VR classroom page (the shared-screen panel and the whiteboard panel). It has two parts.

**Part 1 (Panel enlargement and texture quality):** Both panels are enlarged by a configurable factor (`SCENE_CONFIG.panelScale = 1.12`) while the edge next to the room center stays fixed, so the panels do not overlap. The shared-screen texture is configured for sharp sampling and correct color, and the shared-video and whiteboard-canvas resolutions are logged.

**Part 2 (Focus view):** A user can open a full-attention "focus view" of either panel. A hidden focus plane is shown straight ahead of the viewer at a comfortable distance, over a dimmed backdrop sphere, displaying the same texture as the real panel. The user leaves the view with an "X Exit" button, by pressing the active entry button again, or with the Escape key.

### Description

The classroom is an A-Frame scene rendered inside an Android WebView by `StudentSessionActivity.java`, which loads `vr_classroom.html`. Students view the teacher's shared screen and the live whiteboard on panels placed on a panorama wall. The panels are small at their wall distance (about 23.5 m). Part 1 enlarges them in place, and Part 2 lets the student bring a panel close without moving or modifying it.

### Features List

- Panel scale factor `panelScale = 1.12` for the screen panel and whiteboard panel, with the inner edges fixed and a 70% up / 30% down height growth split.
- Back plates `#screen-back` and `#wb-back` resized to follow the panels with a 0.16 m margin.
- Screen texture quality settings (linear filtering, no mipmaps, maximum anisotropy, correct color space) and resolution logging.
- Focus view for the screen panel and the whiteboard panel, using the same texture object as the source panel.
- "Screen" and "Board" buttons in the Classroom Controls bar, and a small expand icon at the bottom-right of each real panel.
- "X Exit" button on the focus plane, and Escape key exit.
- Dim backdrop sphere with a 250 ms fade.
- Gaze fuse ring, tap, controller and mouse support for all new interactive elements.

### Tech Stack

- HTML and JavaScript in a single file: `Teacher-Student-Android-App/app/src/main/assets/vr_classroom.html`.
- A-Frame with three.js (`AFRAME.THREE`) for the scene, entities, materials and textures.
- Existing custom components and globals in the file: `webrtc-video`, `SCENE_CONFIG`, `wbTexture`, `updateClassroomPanels()`, `triggerVRClick()`, `vr-btn-click` attribute handling, `window.testShare()`.
- Android WebView host (`StudentSessionActivity.java`), which is not modified.
- Verification in a desktop browser and with git.

### Scope and Constraints

- The only file that is edited is `Teacher-Student-Android-App/app/src/main/assets/vr_classroom.html`.
- Existing behavior stays as it is. New behavior is added without refactors, renames or cleanup.
- The working tree already contains uncommitted modifications in other files. Those modifications are outside this feature and are left untouched.

## Glossary

- **VR_Page**: The file `Teacher-Student-Android-App/app/src/main/assets/vr_classroom.html`, loaded by `StudentSessionActivity.java`.
- **Screen_Panel**: The `#screen-container` entity, which contains `#screen-back`, `#screen-board` and `#wait-text`.
- **Whiteboard_Panel**: The `#whiteboard-container` entity, which contains `#wb-back` and `#wb-plane`.
- **Real_Panels**: The Screen_Panel and the Whiteboard_Panel together.
- **Back_Plate**: Either `#screen-back` or `#wb-back`, the background plane behind a panel.
- **Panel_Scaler**: The function `updateClassroomPanels()` and the `SCENE_CONFIG.panelScale` value that it applies.
- **Inner_Edge**: The edge of a panel nearest the room center. This is the left edge of the Screen_Panel and the right edge of the Whiteboard_Panel, as seen from the viewer.
- **Screen_Texture**: The texture assigned as the current `map` of the `#screen-board` material, created from the shared video.
- **Whiteboard_Texture**: The global `wbTexture` object, a canvas texture of the whiteboard canvas.
- **Source_Texture**: The Screen_Texture when focusing the Screen_Panel, or the Whiteboard_Texture when focusing the Whiteboard_Panel.
- **Focus_View**: The mode in which the Focus_Plane, Exit_Button and Dim_Sphere are visible and the focused Real_Panel is hidden.
- **Focus_Plane**: The new hidden plane entity that displays the Source_Texture in Focus_View. It is unlit, opaque, double-sided and rendered above all other scene content.
- **Exit_Button**: The new "X Exit" button entity placed at the top-right corner of the Focus_Plane.
- **Dim_Sphere**: The new hidden sphere entity with radius 10, inward-facing faces, black color and about 90% opacity, with depthWrite off.
- **Focus_Controller**: The new code in the VR_Page that creates the focus entities, enters and exits Focus_View, and syncs the Focus_Plane every frame.
- **Controls_Bar**: The `#vr-hud-console` entity, the world-fixed Classroom Controls bar.
- **Entry_Button**: A new "Screen" or "Board" button inside the Controls_Bar, with an expand icon.
- **Expand_Icon**: The new small clickable icon at the bottom-right of each Real_Panel.
- **Focus_Target**: The Real_Panel that is currently shown in Focus_View, either "screen" or "board".
- **Active_Entry_Button**: The Entry_Button whose Focus_Target is currently shown in Focus_View.
- **Click_Target**: An element that has the `vr-btn-click` attribute and that responds to gaze fuse, tap, controller trigger and mouse click.
- **Fuse_Ring**: The existing gaze-fuse visual and timing behavior used by existing buttons.
- **Click_Debounce**: A 350 ms interval after an accepted action during which further activations of the same new action are ignored.
- **Focus_Distance**: `SCENE_CONFIG.focusDistance`, 3.0 m, the distance from the camera to the Focus_Plane.
- **Focus_Center_Y**: `SCENE_CONFIG.focusCenterY`, about 1.9 m, the world height of the Focus_Plane center.
- **Focus_Width**: `SCENE_CONFIG.focusWidth`, 3.0 m, the width of the Focus_Plane. This key is added to `SCENE_CONFIG`.
- **Bar_Clearance**: The vertical gap of at least 0.12 m between the top edge of the Controls_Bar and the bottom edge of the Focus_Plane.
- **Waiting_Look**: The Focus_Plane appearance when no screen share exists: background color `#111827` with the waiting text.
- **Test_Share**: The existing `window.testShare()` function that starts a fake screen share.
- **Protected_Code**: The existing screen sharing and video texture handling, whiteboard drawing and sync, Firebase logic, Jitsi logic, gaze/fuse/tap and controller input handlers, panorama and panel placement, and existing control buttons and handlers in the VR_Page, plus all Java and Kotlin files.
- **Edit_Script**: The latin-1 script used to apply byte-exact edits to the VR_Page.

## Requirements

### Requirement 1: Panel scale configuration

**User Story:** As a student, I want the screen and whiteboard panels to be larger, so that content is easier to read from my seat.

#### Acceptance Criteria

1. THE VR_Page SHALL define `SCENE_CONFIG.panelScale` with the value 1.12.
2. WHEN the Panel_Scaler runs, THE Panel_Scaler SHALL set the width of the Screen_Panel content plane to the base screen width multiplied by `SCENE_CONFIG.panelScale`.
3. WHEN the Panel_Scaler runs, THE Panel_Scaler SHALL set the height of the Screen_Panel content plane to the base screen height multiplied by `SCENE_CONFIG.panelScale`.
4. WHEN the Panel_Scaler runs, THE Panel_Scaler SHALL set the width of the Whiteboard_Panel content plane to the base whiteboard width multiplied by `SCENE_CONFIG.panelScale`.
5. WHEN the Panel_Scaler runs, THE Panel_Scaler SHALL set the height of the Whiteboard_Panel content plane to the base whiteboard height multiplied by `SCENE_CONFIG.panelScale`.
6. WHEN the Panel_Scaler runs more than once with the same inputs, THE Panel_Scaler SHALL produce the same panel sizes and positions as after the first run.

### Requirement 2: Fixed inner edges and asymmetric growth

**User Story:** As a student, I want the enlarged panels to grow away from the room center, so that the two panels do not overlap.

#### Acceptance Criteria

1. WHEN the Panel_Scaler enlarges the Screen_Panel, THE Panel_Scaler SHALL keep the Inner_Edge of the Screen_Panel at the same world position as before the enlargement, so that the width increase extends to the right.
2. WHEN the Panel_Scaler enlarges the Whiteboard_Panel, THE Panel_Scaler SHALL keep the Inner_Edge of the Whiteboard_Panel at the same world position as before the enlargement, so that the width increase extends to the left.
3. WHEN the Panel_Scaler enlarges a Real_Panel, THE Panel_Scaler SHALL distribute the height increase as 70% above and 30% below the previous vertical extent.
4. WHEN the Panel_Scaler has run, THE VR_Page SHALL show the Screen_Panel and the Whiteboard_Panel with no overlapping horizontal extents, as measured by the world-space edge positions of the two panels.
5. WHEN the Panel_Scaler has run, THE VR_Page SHALL leave the rotation of each Real_Panel unchanged from its value before the enlargement.

### Requirement 3: Back plate resizing

**User Story:** As a student, I want the frame behind each panel to match the enlarged panel, so that the panels keep a consistent border.

#### Acceptance Criteria

1. WHEN the Panel_Scaler runs, THE Panel_Scaler SHALL set the width of `#screen-back` to the Screen_Panel content plane width plus 0.16 m.
2. WHEN the Panel_Scaler runs, THE Panel_Scaler SHALL set the height of `#screen-back` to the Screen_Panel content plane height plus 0.16 m.
3. WHEN the Panel_Scaler runs, THE Panel_Scaler SHALL set the width of `#wb-back` to the Whiteboard_Panel content plane width plus 0.16 m.
4. WHEN the Panel_Scaler runs, THE Panel_Scaler SHALL set the height of `#wb-back` to the Whiteboard_Panel content plane height plus 0.16 m.
5. WHEN the Panel_Scaler runs, THE Panel_Scaler SHALL keep each Back_Plate centered on its content plane.

### Requirement 4: Screen texture quality

**User Story:** As a student, I want the shared screen to look sharp and correctly colored, so that text and images are legible.

#### Acceptance Criteria

1. WHEN the Screen_Texture is created or replaced, THE VR_Page SHALL set the Screen_Texture minification filter and magnification filter to linear filtering.
2. WHEN the Screen_Texture is created or replaced, THE VR_Page SHALL disable mipmap generation on the Screen_Texture.
3. WHEN the Screen_Texture is created or replaced, THE VR_Page SHALL set the Screen_Texture anisotropy to the maximum value supported by the renderer.
4. WHILE the renderer output encoding is sRGB, THE VR_Page SHALL set the Screen_Texture color space to sRGB.
5. WHEN a screen share starts, THE VR_Page SHALL log the width and height in pixels of the shared video.
6. THE VR_Page SHALL leave the texture settings of the Whiteboard_Texture unchanged.

### Requirement 5: Whiteboard canvas resolution logging

**User Story:** As a developer, I want to know the whiteboard canvas resolution, so that I can detect blurry whiteboard output.

#### Acceptance Criteria

1. WHEN the whiteboard canvas is available, THE VR_Page SHALL log the width and height in pixels of the whiteboard canvas.
2. IF the whiteboard canvas width is below 1600 pixels, THEN THE VR_Page SHALL log a warning that states the measured width.
3. WHILE the whiteboard canvas width is 1600 pixels or more, THE VR_Page SHALL log the resolution without emitting a warning.
4. THE VR_Page SHALL keep the whiteboard canvas width, canvas height and drawing code unchanged.

### Requirement 6: Focus entities creation and initial state

**User Story:** As a student, I want the focus view elements to exist but stay out of the way until I need them, so that the normal classroom view is unchanged.

#### Acceptance Criteria

1. THE Focus_Controller SHALL create the Focus_Plane, the Exit_Button and the Dim_Sphere in the hidden state.
2. THE Focus_Controller SHALL create the Focus_Plane with an unlit material, full opacity, double-sided rendering and a render order above all other scene content.
3. THE Focus_Controller SHALL create the Dim_Sphere with radius 10, inward-facing faces, black color, an opacity of 0.9, depthWrite off and no `vr-btn-click` attribute.
4. THE Focus_Controller SHALL create the Exit_Button as a Click_Target at the top-right corner of the Focus_Plane, labeled "X Exit".
5. WHEN the VR_Page loads, THE Focus_Controller SHALL perform no focus actions, create no video texture and create no canvas.
6. THE VR_Page SHALL define `SCENE_CONFIG.focusWidth` with the value 3.0 alongside the existing `focusDistance` and `focusCenterY` keys.

### Requirement 7: Entry buttons in the Controls_Bar

**User Story:** As a student, I want "Screen" and "Board" buttons in the Classroom Controls bar, so that I can open a panel in focus view with the controls I already use.

#### Acceptance Criteria

1. THE VR_Page SHALL add an Entry_Button labeled "Screen" and an Entry_Button labeled "Board" to the Controls_Bar, each showing an expand icon.
2. THE VR_Page SHALL give each Entry_Button the same visual style and the same Click_Target and Fuse_Ring behavior as the existing Controls_Bar buttons.
3. THE VR_Page SHALL keep the existing Controls_Bar buttons, their positions and their handlers unchanged.
4. WHEN a user activates an Entry_Button while Focus_View is closed, THE Focus_Controller SHALL enter Focus_View with the Focus_Target of that Entry_Button.
5. WHEN a user activates an Entry_Button while Focus_View is open on a different Focus_Target, THE Focus_Controller SHALL switch the Focus_Target to that of the activated Entry_Button.
6. WHEN a user activates the Active_Entry_Button, THE Focus_Controller SHALL exit Focus_View.
7. WHILE Focus_View is open, THE Controls_Bar SHALL remain visible and accept input.

### Requirement 8: Expand icons on the real panels

**User Story:** As a student, I want an expand icon on each panel, so that I can open the panel directly by looking at it.

#### Acceptance Criteria

1. THE VR_Page SHALL place an Expand_Icon at the bottom-right corner of the Screen_Panel and an Expand_Icon at the bottom-right corner of the Whiteboard_Panel.
2. THE VR_Page SHALL make each Expand_Icon a Click_Target that supports gaze fuse, tap, controller and mouse activation.
3. WHEN a user activates the Expand_Icon of a Real_Panel, THE Focus_Controller SHALL enter Focus_View with that Real_Panel as the Focus_Target.
4. WHILE a Real_Panel is hidden by Focus_View, THE VR_Page SHALL hide the Expand_Icon of that Real_Panel together with the panel.
5. WHEN the Panel_Scaler resizes a Real_Panel, THE Panel_Scaler SHALL keep the Expand_Icon of that panel at the bottom-right corner of the resized panel.

### Requirement 9: Exit methods

**User Story:** As a student, I want several ways to leave focus view, so that I can always return to the classroom.

#### Acceptance Criteria

1. WHEN a user activates the Exit_Button, THE Focus_Controller SHALL exit Focus_View.
2. WHEN the Escape key is pressed while Focus_View is open, THE Focus_Controller SHALL exit Focus_View.
3. THE Focus_Controller SHALL handle the Escape key through one new `keydown` listener and SHALL leave the existing input handlers unedited.
4. WHEN the Escape key is pressed while Focus_View is closed, THE Focus_Controller SHALL take no action.
5. WHEN Focus_View exits, THE Focus_Controller SHALL hide the Focus_Plane, the Exit_Button and the Dim_Sphere, and restore the visibility of both Real_Panels and their Expand_Icons.

### Requirement 10: Real panel preservation

**User Story:** As a student, I want the panels to be exactly as before after I leave focus view, so that nothing in the classroom shifts.

#### Acceptance Criteria

1. WHEN Focus_View is entered, THE Focus_Controller SHALL set `visible` to false on `#screen-container` and `#whiteboard-container`.
2. WHEN Focus_View exits, THE Focus_Controller SHALL restore `visible` to true on `#screen-container` and `#whiteboard-container`.
3. WHILE Focus_View is open, THE Focus_Controller SHALL keep the attributes, position, rotation and scale of the Real_Panels unchanged.
4. WHEN Focus_View exits, THE VR_Page SHALL show each Real_Panel with the same position, rotation and size that it had before Focus_View was entered.

### Requirement 11: Shared texture use

**User Story:** As a student, I want the focus view to show the live content without extra load, so that playback stays smooth.

#### Acceptance Criteria

1. WHEN the Focus_Target is the Screen_Panel, THE Focus_Controller SHALL assign the current `map` of the `#screen-board` material to the Focus_Plane material as the same texture object.
2. WHEN the Focus_Target is the Whiteboard_Panel, THE Focus_Controller SHALL assign the global `wbTexture` to the Focus_Plane material as the same texture object.
3. THE Focus_Controller SHALL create no second video texture, no second video element and no second whiteboard canvas.
4. WHILE Focus_View is open, THE Focus_Controller SHALL, on every rendered frame, re-synchronize the Focus_Plane texture and color with the source panel material.
5. WHILE Focus_View is open on the Whiteboard_Panel, THE Focus_Plane SHALL show whiteboard changes made by the existing drawing and sync code without user action.
6. WHILE Focus_View is open on the Screen_Panel and the Screen_Texture is replaced by the existing sharing code, THE Focus_Plane SHALL display the replacement texture on the next rendered frame.

### Requirement 12: Waiting look without a share

**User Story:** As a student, I want a clear message when no screen is shared, so that I know the empty panel is not a fault.

#### Acceptance Criteria

1. WHILE the Focus_Target is the Screen_Panel and the `#screen-board` material has no `map`, THE Focus_Plane SHALL show the Waiting_Look.
2. WHEN a screen share starts while the Waiting_Look is shown, THE Focus_Plane SHALL replace the Waiting_Look with the Screen_Texture.
3. WHEN a screen share ends while Focus_View is open on the Screen_Panel, THE Focus_Plane SHALL show the Waiting_Look.

### Requirement 13: Focus plane placement and size

**User Story:** As a student, I want the focused content straight ahead at a comfortable size, so that I can read it without turning my head.

#### Acceptance Criteria

1. WHEN Focus_View is entered, THE Focus_Controller SHALL place the Focus_Plane at a fixed world position straight ahead of the camera yaw at the time of entry, at a horizontal distance equal to Focus_Distance and at a height equal to Focus_Center_Y.
2. WHEN Focus_View is entered, THE Focus_Controller SHALL rotate the Focus_Plane to face the camera.
3. WHILE Focus_View is open, THE Focus_Plane SHALL keep its world position and rotation when the camera moves or turns.
4. THE Focus_Controller SHALL set the Focus_Plane width to Focus_Width.
5. WHEN the Focus_Target is the Screen_Panel and the shared video aspect ratio is known, THE Focus_Controller SHALL set the Focus_Plane height to Focus_Width divided by the video aspect ratio.
6. IF the shared video aspect ratio is not known, THEN THE Focus_Controller SHALL use an aspect ratio of 16:9 for the Screen_Panel Focus_Plane.
7. WHEN the Focus_Target is the Whiteboard_Panel, THE Focus_Controller SHALL set the Focus_Plane height to Focus_Width divided by the whiteboard canvas aspect ratio, with the aspect ratio clamped to the range 1.0 to 2.0.
8. THE Focus_Plane SHALL fill its entire area with the source content, without letterbox bars.
9. WHEN the video aspect ratio changes while Focus_View is open on the Screen_Panel, THE Focus_Controller SHALL update the Focus_Plane height to match the new aspect ratio.

### Requirement 14: Clearance above the Controls_Bar

**User Story:** As a student, I want the focused content to stay clear of the controls, so that the bar remains usable.

#### Acceptance Criteria

1. WHEN the Focus_Plane is placed, THE Focus_Controller SHALL keep the bottom edge of the Focus_Plane at least 0.12 m above the top edge of the Controls_Bar.
2. IF the bottom edge of the Focus_Plane computed from Focus_Center_Y and the plane height is less than 0.12 m above the top edge of the Controls_Bar, THEN THE Focus_Controller SHALL raise the Focus_Plane until the Bar_Clearance is met.
3. WHILE Focus_View is open, THE Focus_Plane SHALL not cover any part of the Controls_Bar as seen from the camera.

### Requirement 15: Dim sphere behavior

**User Story:** As a student, I want the surroundings dimmed in focus view, so that I can concentrate on the content.

#### Acceptance Criteria

1. WHEN Focus_View is entered, THE Focus_Controller SHALL show the Dim_Sphere and fade its opacity from 0 to 0.9 over 250 ms.
2. WHEN Focus_View exits, THE Focus_Controller SHALL fade the Dim_Sphere opacity from its current value to 0 over 250 ms and then hide the Dim_Sphere.
3. THE Dim_Sphere SHALL be centered on the camera position at the time of entry and have a radius of 10.
4. THE Dim_Sphere SHALL not respond to gaze, tap, controller or mouse activation.
5. WHILE Focus_View is open, THE Focus_Plane, the Exit_Button and the Controls_Bar SHALL render in front of the Dim_Sphere.

### Requirement 16: Input robustness

**User Story:** As a student, I want every new control to respond once per action in VR, on a phone and with a mouse, so that the view does not flicker open and closed.

#### Acceptance Criteria

1. THE Focus_Controller SHALL give every new interactive element (each Entry_Button, each Expand_Icon and the Exit_Button) the `vr-btn-click` attribute.
2. WHEN `window.triggerVRClick()` runs, THE VR_Page SHALL activate new interactive elements through the same path as existing Click_Targets, so that gaze fuse, tap and controller input work for them.
3. WHEN a single user action causes both the cursor click and the window click to fire, THE Focus_Controller SHALL perform the requested action once.
4. WHEN an action is accepted, THE Focus_Controller SHALL ignore further activations of that action for 350 ms.
5. WHEN the gaze cursor enters a new interactive element, THE VR_Page SHALL start the Fuse_Ring for that element in the same way as for existing buttons.
6. WHILE the VR_Page runs in 2D mode, THE Entry_Buttons, Expand_Icons and Exit_Button SHALL respond to mouse hover and mouse click.

### Requirement 17: Preservation of existing behavior

**User Story:** As a maintainer, I want existing classroom features to keep working exactly as before, so that this change carries no regression risk.

#### Acceptance Criteria

1. THE VR_Page SHALL apply all edits only to `Teacher-Student-Android-App/app/src/main/assets/vr_classroom.html`.
2. THE Edit_Script SHALL leave `vr_classroom_fixed.html`, all other backup files and all Java and Kotlin files unedited.
3. THE Edit_Script SHALL read and write the VR_Page as latin-1, insert ASCII characters only, keep LF line endings and keep all existing non-ASCII (mojibake) bytes unchanged.
4. THE VR_Page SHALL leave the Protected_Code without edits, other than the additions required by Requirements 1 to 16.
5. THE VR_Page SHALL perform no focus action, no texture change and no logging of resolutions at load time other than what Requirements 4 and 5 define for share start and canvas availability.
6. WHEN Focus_View exits, THE VR_Page SHALL show the classroom exactly as it appeared before Focus_View was entered.

### Requirement 18: Verification evidence

**User Story:** As a reviewer, I want recorded evidence from a browser run, so that I can accept the change without re-testing everything.

#### Acceptance Criteria

1. WHEN verification runs in a browser with `window.testShare()`, THE verification record SHALL list the panel sizes and the world edge positions of both Real_Panels before and after Part 1, and SHALL show that the panels do not overlap.
2. WHEN verification enters Focus_View on the Screen_Panel, THE verification record SHALL show a Focus_Plane size of about 3.0 m by 1.7 m.
3. WHEN verification enters Focus_View on the Screen_Panel, THE verification record SHALL show that the Focus_Plane material `map` is the same object as the `#screen-board` material `map`.
4. WHEN verification enters Focus_View on the Screen_Panel, THE verification record SHALL show a clearance of at least 0.12 m between the Focus_Plane bottom edge and the Controls_Bar top edge.
5. WHEN verification exits Focus_View, THE verification record SHALL show that the position, rotation and size of each Real_Panel are equal to their values before entry.
6. WHEN verification enters Focus_View on the Whiteboard_Panel, THE verification record SHALL show the Focus_Plane using `wbTexture`, and SHALL show an exit with the Escape key.
7. WHEN verification exits Focus_View with the Exit_Button, THE verification record SHALL show the exit triggered by simulated gaze events in the order `mouseenter`, fusing, `click`.
8. THE verification record SHALL include the output of `git status --short` and `git diff --stat`.
9. THE verification record SHALL state that the screen-share code, whiteboard code, Firebase code, Jitsi code and all Java and Kotlin files have no edits from this feature, and SHALL identify the pre-existing uncommitted changes in the working tree as a baseline.
10. THE verification record SHALL list every item that could not be verified, including real headset, Android WebView and physical controller behavior if they were not tested.
