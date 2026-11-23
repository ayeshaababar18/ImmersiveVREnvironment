# Requirements Document

## Introduction

This feature fixes five defects and gaps found during QA of the VR Classroom system (test cases 25, 27, 54, 56, 86 and items 4, 5, 7). No QA test case document exists in the repository, so the requirements are derived from the QA references supplied by the user and from the current code.

The five changes are:

1. **Enrollment enforcement (test cases 25, 27):** The enrollment field accepts either an email address or an alphanumeric student ID / roll number (for example `FA21-BCS-045`), and the Teacher_Dashboard resolves the student by either value.
2. **Controller mapping (test cases 54, 56):** A Bluetooth gamepad or Cardboard remote drives gaze-aimed clicks, microphone toggling and menu actions in the VR_Classroom. 6DoF hand controllers are out of scope.
3. **Mute enforcement and raise hand (test case 86):** A student muted by the teacher cannot unmute until the teacher unmutes that student. A raise-hand ("request to speak") action is visible to the teacher.
4. **"Active in VR" status (items 4, 5):** Only a student who is currently in VR mode is shown as "Active in VR". Every other present student is shown as "Active".
5. **Teacher flow (item 7):** The teacher flow (Android app, then web login, then Jitsi login) keeps both logins and completes reliably, and the teacher holds moderator rights on Jitsi (mute, kick, end class).

Files that carry the affected logic are kept in sync across the web and Android copies (see Requirement 8).

## Glossary

- **Teacher_Dashboard**: The teacher-facing interface, implemented by `TeacherDashboardActivity.java`, `Teacher-Web-Dashboard/dashboard.html`, `Teacher-Web-Dashboard/index.html`, `Teacher-Web-Dashboard/classroom.html` and `assets/teacher_dashboard.html`.
- **Teacher_Session**: The teacher's live class screen, implemented by `TeacherSessionActivity.java` and its `WebAppInterface` / `AndroidBridge`.
- **Student_Session**: The student's live class screen, implemented by `StudentSessionActivity.java`.
- **VR_Classroom**: The A-Frame scene implemented by `assets/vr_classroom.html` (Android) and `Teacher-Web-Dashboard/student.html` (web).
- **Roster**: The list of students in a class session shown to the teacher.
- **Enrollment_Field**: The input in the Teacher_Dashboard in which the teacher types the identifier of a student to enroll.
- **Enrollment_Record**: The pair of database entries `classes/{classId}/enrolledStudents/{uid}` and `enrollments/{uid}/{classId}`.
- **Student_Identifier**: Either an email address or an alphanumeric student ID / roll number (letters, digits and hyphens, for example `FA21-BCS-045`).
- **Firebase_DB**: The Firebase Realtime Database used by all clients.
- **Participant_Node**: The database node `sessions/{room}/participants/{uid}`.
- **Session_Mute_Flag**: The value `sessions/{room}/isMuted`.
- **Teacher_Mute_Lock**: The per-student state stored in the Participant_Node (`isMuted` and `mutedByTeacher`) that records that the teacher has muted the student.
- **Mic_Button**: The element `btn-mic` in the VR_Classroom that toggles the student's microphone.
- **Hand_Button**: The element `btn-hand` in the VR_Classroom that toggles the student's raised-hand state.
- **Raised_Hand_State**: The boolean `raisedHand` in the Participant_Node.
- **VR_Presence_Flag**: The boolean `inVR` in the Participant_Node, true only while the student is in VR mode.
- **VR_Mode**: The state in which the VR_Classroom is in A-Frame `vr-mode` or in stereoscopic Cardboard mode (`isStereoMode`).
- **Main_Controller**: A Bluetooth gamepad or a Cardboard remote connected to the student's device.
- **Gaze_Reticle**: The cursor at the center of the student's view that determines which element is targeted.
- **Select_Button**: The primary action input of the Main_Controller, including the Cardboard remote select event.
- **Controller_Mapping**: The table that associates each Main_Controller input with a VR_Classroom action.
- **Web_Login**: The sign-in step performed in the web page loaded by the Teacher_Session.
- **Jitsi_Login**: The sign-in step that authenticates the teacher with the Jitsi server so that the teacher joins the Jitsi room as moderator.
- **Jitsi_Room**: The Jitsi conference for a class, named `vrclassroom_{code}` in lowercase.
- **Token_Server**: The service implemented by `AgoraTokenServer/server.js`.
- **Moderator_Rights**: The Jitsi permissions to mute a participant, kick a participant and end the conference for all participants.
- **Teacher_Flow**: The sequence in which the teacher opens the Android app, completes the Web_Login and completes the Jitsi_Login.

## Requirements

### Requirement 1: Enrollment by email or student ID

**User Story:** As a teacher, I want to enroll a student by typing either an email address or a student ID / roll number, so that I can enroll students whose email I do not have.

#### Acceptance Criteria

1. THE Enrollment_Field SHALL accept a Student_Identifier that is either a valid email address or an alphanumeric student ID / roll number containing letters, digits and hyphens.
2. WHEN the teacher submits a Student_Identifier that contains the character "@", THE Teacher_Dashboard SHALL look up the student by email address.
3. WHEN the teacher submits a Student_Identifier that does not contain the character "@", THE Teacher_Dashboard SHALL look up the student by student ID / roll number.
4. WHEN the lookup finds exactly one student, THE Teacher_Dashboard SHALL write the Enrollment_Record for that student's uid and the selected class.
5. THE Teacher_Dashboard SHALL compare Student_Identifier values case-insensitively and ignore leading and trailing whitespace.
6. IF the lookup finds no student for the submitted Student_Identifier, THEN THE Teacher_Dashboard SHALL display the message "No student found for <Student_Identifier>" and write no Enrollment_Record.
7. IF the lookup finds more than one student for the submitted Student_Identifier, THEN THE Teacher_Dashboard SHALL display an ambiguity error and write no Enrollment_Record.
8. IF the submitted Student_Identifier is empty or contains characters other than letters, digits, hyphens, and the characters allowed in an email address, THEN THE Teacher_Dashboard SHALL display a validation message and perform no lookup.
9. IF the student is already enrolled in the selected class, THEN THE Teacher_Dashboard SHALL display the message "Student already enrolled" and leave the existing Enrollment_Record unchanged.
10. WHEN a student account is created, THE System SHALL store the student ID / roll number in the student's profile in a form that the lookup in criterion 3 can query.
11. WHEN an enrolled student attempts to join a class session, THE Student_Session SHALL permit the join only if an Enrollment_Record exists for that student and class.
12. IF a student without an Enrollment_Record attempts to join a class session, THEN THE Student_Session SHALL deny the join and display the message "You are not enrolled in this class".

### Requirement 2: Main controller select drives gaze clicks

**User Story:** As a student using a Bluetooth gamepad or Cardboard remote, I want the select button to click whatever I am looking at, so that I can operate the classroom without touching the screen.

#### Acceptance Criteria

1. WHEN the Main_Controller sends a Select_Button press while the Gaze_Reticle targets a clickable element, THE VR_Classroom SHALL dispatch a click event to that element.
2. WHEN the Main_Controller sends a Select_Button press while the Gaze_Reticle targets no clickable element, THE VR_Classroom SHALL dispatch no click event.
3. WHEN the Cardboard remote sends its select event, THE VR_Classroom SHALL treat the event as a Select_Button press.
4. WHEN a gamepad is connected or disconnected, THE VR_Classroom SHALL update the active Main_Controller within 1 second and display a connection notice for 3 seconds.
5. WHILE the VR_Classroom is in VR_Mode, THE VR_Classroom SHALL poll the connected gamepad at least 30 times per second.
6. THE VR_Classroom SHALL produce one click event per Select_Button press, regardless of how long the button is held.

### Requirement 3: Main controller button mapping

**User Story:** As a student using a Bluetooth gamepad, I want dedicated buttons for the microphone, the menu and raising my hand, so that I can use these actions without aiming at them.

#### Acceptance Criteria

1. THE VR_Classroom SHALL define the Controller_Mapping in one table in the source, associating each Main_Controller input with exactly one action.
2. WHEN the mic-mapped button of the Main_Controller is pressed, THE VR_Classroom SHALL invoke the same action as a click on the Mic_Button.
3. WHEN the menu-mapped button of the Main_Controller is pressed, THE VR_Classroom SHALL open the menu if the menu is closed and close the menu if the menu is open.
4. WHEN the hand-mapped button of the Main_Controller is pressed, THE VR_Classroom SHALL invoke the same action as a click on the Hand_Button.
5. WHEN the mic-mapped button is pressed while the Teacher_Mute_Lock is active for the student, THE VR_Classroom SHALL keep the microphone off and display the message "Muted by teacher".
6. WHERE the gamepad reports the standard mapping, THE VR_Classroom SHALL use the standard gamepad button indices from the Controller_Mapping.
7. WHERE the gamepad does not report the standard mapping, THE VR_Classroom SHALL use the Select_Button action for button index 0 and ignore other button indices.
8. THE VR_Classroom SHALL display the Controller_Mapping in the help overlay of the VR_Classroom.
9. WHERE a 6DoF hand controller is connected, THE VR_Classroom SHALL retain the existing `laser-controls` behavior without changes to its mapping.

### Requirement 4: Teacher mute lock on the student microphone

**User Story:** As a teacher, I want a student I have muted to be unable to turn the microphone back on, so that the mute stays in effect until I choose to lift it.

#### Acceptance Criteria

1. WHEN the teacher mutes a student, THE Teacher_Session SHALL set `isMuted` and `mutedByTeacher` to true in that student's Participant_Node.
2. WHEN the teacher mutes all students, THE Teacher_Session SHALL set the Session_Mute_Flag to true and set `isMuted` and `mutedByTeacher` to true in every student Participant_Node.
3. WHEN the Teacher_Mute_Lock becomes active for a student, THE VR_Classroom SHALL turn the student's microphone off within 2 seconds.
4. WHILE the Teacher_Mute_Lock is active for a student, THE VR_Classroom SHALL disable the Mic_Button and display a locked indicator on the Mic_Button.
5. WHILE the Teacher_Mute_Lock is active for a student, THE VR_Classroom SHALL keep the microphone off in response to any click on the Mic_Button or any Main_Controller input.
6. WHILE the Teacher_Mute_Lock is active for a student, THE Student_Session SHALL keep the Teacher_Mute_Lock in the Participant_Node until the teacher unmutes the student.
7. WHEN the teacher unmutes a student, THE Teacher_Session SHALL set `isMuted` and `mutedByTeacher` to false in that student's Participant_Node.
8. WHEN the teacher unmutes all students, THE Teacher_Session SHALL set the Session_Mute_Flag to false and set `isMuted` and `mutedByTeacher` to false in every student Participant_Node.
9. WHEN the Teacher_Mute_Lock is cleared for a student, THE VR_Classroom SHALL enable the Mic_Button, remove the locked indicator and leave the microphone off until the student turns the microphone on.
10. WHEN a muted student rejoins the session while the Teacher_Mute_Lock is active, THE VR_Classroom SHALL start with the microphone off and the Mic_Button locked.
11. IF a muted student attempts to turn the microphone on while the Teacher_Mute_Lock is active, THEN THE VR_Classroom SHALL display the message "Muted by teacher" for 3 seconds.
12. IF the Participant_Node cannot be read because of a network error, THEN THE VR_Classroom SHALL keep the last known state of the Teacher_Mute_Lock and retry the read until the read succeeds.
13. THE Teacher_Dashboard SHALL display a muted indicator next to each student whose Teacher_Mute_Lock is active.

### Requirement 5: Raise hand (request to speak)

**User Story:** As a student, I want to raise my hand to request to speak, so that the teacher knows I want to talk, including when I am muted.

#### Acceptance Criteria

1. WHEN the student activates the Hand_Button while the Raised_Hand_State is false, THE VR_Classroom SHALL set the Raised_Hand_State to true in the student's Participant_Node.
2. WHEN the student activates the Hand_Button while the Raised_Hand_State is true, THE VR_Classroom SHALL set the Raised_Hand_State to false in the student's Participant_Node.
3. WHILE the Teacher_Mute_Lock is active for a student, THE VR_Classroom SHALL keep the Hand_Button enabled.
4. WHEN the Raised_Hand_State of a student becomes true, THE Teacher_Dashboard SHALL display a raised-hand indicator and the text "Has a Question" for that student on the Roster within 2 seconds.
5. WHEN the Raised_Hand_State of a student becomes true, THE Teacher_Dashboard SHALL play a notification sound or visual alert once.
6. WHEN the teacher unmutes a student whose Raised_Hand_State is true, THE Teacher_Session SHALL set the Raised_Hand_State of that student to false.
7. WHEN the teacher lowers the hand of a student from the Roster, THE Teacher_Session SHALL set the Raised_Hand_State of that student to false.
8. WHEN a student leaves the session, THE Student_Session SHALL set the Raised_Hand_State of that student to false.
9. THE Roster SHALL list students with a true Raised_Hand_State before students with a false Raised_Hand_State, ordered by the time the hand was raised.

### Requirement 6: "Active in VR" status

**User Story:** As a teacher, I want the roster to show "Active in VR" only for students who are in VR mode, so that I can tell which students are using a headset.

#### Acceptance Criteria

1. WHEN a student enters VR_Mode, THE VR_Classroom SHALL set the VR_Presence_Flag to true in the student's Participant_Node.
2. WHEN a student exits VR_Mode, THE VR_Classroom SHALL set the VR_Presence_Flag to false in the student's Participant_Node.
3. WHEN a student leaves the session, THE Student_Session SHALL set the VR_Presence_Flag to false in the student's Participant_Node.
4. WHEN the VR_Classroom page is closed or the connection is lost while the VR_Presence_Flag is true, THE Firebase_DB SHALL set the VR_Presence_Flag to false through an `onDisconnect` handler registered when the flag was set to true.
5. WHEN a student joins the session, THE VR_Classroom SHALL initialize the VR_Presence_Flag to false.
6. WHILE a student's VR_Presence_Flag is true and the Raised_Hand_State is false, THE Roster SHALL display the status text "Active in VR" for that student.
7. WHILE a student is present in the session, the VR_Presence_Flag is false and the Raised_Hand_State is false, THE Roster SHALL display the status text "Active" for that student.
8. WHILE a student's Raised_Hand_State is true, THE Roster SHALL display the raised-hand status text and keep a VR indicator visible only if the VR_Presence_Flag is true.
9. WHEN the VR_Presence_Flag of a student changes, THE Roster SHALL update the displayed status within 2 seconds.
10. THE Roster in `Teacher-Web-Dashboard/classroom.html`, `TeacherDashboardActivity.java` and `assets/teacher_dashboard.html` SHALL use the same rule for choosing between "Active in VR" and "Active".

### Requirement 7: Reliable teacher flow with moderator rights

**User Story:** As a teacher, I want to move from the app to the web login and then the Jitsi login without errors, and to control the class as moderator, so that I can mute, remove students and end the class.

#### Acceptance Criteria

1. THE Teacher_Flow SHALL retain both the Web_Login and the Jitsi_Login as separate steps.
2. WHEN the teacher starts a class from the Android app, THE Teacher_Session SHALL load `assets/teacher_dashboard.html` through the WebViewAssetLoader and expose the AndroidBridge to the page before the Web_Login step is shown.
3. WHEN the Web_Login succeeds, THE Teacher_Session SHALL start the Jitsi_Login within 2 seconds without requiring further input from the teacher beyond the Jitsi_Login credentials.
4. WHEN the Jitsi_Login succeeds, THE Teacher_Session SHALL join the Jitsi_Room with Moderator_Rights.
5. WHILE the teacher is in the Jitsi_Room with Moderator_Rights, THE Teacher_Session SHALL provide actions to mute a participant, kick a participant and end the class for all participants.
6. WHEN the teacher ends the class, THE Teacher_Session SHALL remove all participants from the Jitsi_Room and set the session status in Firebase_DB to ended.
7. IF the Web_Login fails, THEN THE Teacher_Session SHALL display the failure reason and keep the Web_Login step available for retry without restarting the app.
8. IF the Jitsi_Login fails, THEN THE Teacher_Session SHALL display the failure reason and offer a retry of the Jitsi_Login only, without repeating the Web_Login.
9. IF the Jitsi_Login does not complete within 30 seconds, THEN THE Teacher_Session SHALL stop the attempt and display a timeout message with a retry action.
10. IF the teacher joins the Jitsi_Room without Moderator_Rights, THEN THE Teacher_Session SHALL display the message "Moderator rights not granted" and disable the mute, kick and end-class actions.
11. WHEN the Android app is sent to the background and returned to the foreground during the Teacher_Flow, THE Teacher_Session SHALL resume at the step that was active before the app was backgrounded, without repeating a completed login.
12. WHEN the teacher has a valid Web_Login session and reopens the Teacher_Session, THE Teacher_Session SHALL skip the Web_Login step.
13. THE Teacher_Session SHALL log each step of the Teacher_Flow (app start, Web_Login, Jitsi_Login, room join, moderator confirmation) with a timestamp and outcome.
14. WHERE the Token_Server participates in issuing the teacher's Jitsi credentials, THE Token_Server SHALL return a response to the Jitsi credential request within 3 seconds or return an error status with a message.

### Requirement 8: Consistency across copies

**User Story:** As a developer, I want the web and Android copies of each affected file to behave the same, so that a fix works on every platform.

#### Acceptance Criteria

1. WHEN a requirement in this document changes logic in a file that has a web copy and an Android copy, THE change SHALL be applied to both copies: `Teacher-Web-Dashboard/{dashboard,index,student,classroom}.html`, `Teacher-Student-Android-App/app/src/main/assets/{teacher_dashboard,vr_classroom}.html` and `AgoraTokenServer/server.js` where applicable.
2. THE modified HTML files SHALL preserve all existing element IDs and `onclick` handler names.
3. THE modified files SHALL keep the existing database paths `classes/{classId}/enrolledStudents/{uid}`, `enrollments/{uid}/{classId}` and `sessions/{room}/participants/{uid}` unchanged.
4. WHEN the Android and web copies of a file are compared after the change, THE shared logic for Requirements 1, 4, 5 and 6 SHALL produce identical Firebase_DB writes for identical user actions.
