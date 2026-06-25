# Chapter 4: Test Case Execution Results

This section presents the executed test cases for the Final 1 implemented user stories of the Immersive VR Classroom system. The format follows the FYP game-development template, where each test case includes the planned input, expected result, and actual result observed during implementation/testing.

## Test Case 1: Registration

Table 4-1: Verify successful user registration

| Field | Detail |
|---|---|
| Test ID | E1-US1-TC1 |
| US ID | E1-US1 |
| Test Case Description | Verify that a new teacher or student can register using valid account details. |
| Inputs | Enter full name, valid email address, password, confirm password, select role, and tap Register. |
| Expected Result | The account should be created in Firebase Authentication, user profile data should be saved in Firebase Realtime Database, and the user should be redirected to the login screen. |
| Actual Result | Passed. The account was created successfully, profile data was stored under the user record, and the app moved back to the login screen. |

## Test Case 2: Secure Login

Table 4-2: Verify login and role-based routing

| Field | Detail |
|---|---|
| Test ID | E1-US2-TC1 |
| US ID | E1-US2 |
| Test Case Description | Verify that a registered user can log in and is redirected according to the selected role. |
| Inputs | Enter registered email and password, then tap Login. |
| Expected Result | Firebase should authenticate the credentials and the app should route the user to the Teacher Dashboard or Student Home Screen based on the stored role. |
| Actual Result | Passed. Valid credentials were authenticated, teacher users opened the Teacher Dashboard, and student users opened the Student Home Screen. |

## Test Case 3: Password Reset

Table 4-3: Verify password recovery email

| Field | Detail |
|---|---|
| Test ID | E1-US4-TC1 |
| US ID | E1-US4 |
| Test Case Description | Verify that a user can request a password reset link using a registered email address. |
| Inputs | Open Forgot Password screen, enter registered email address, and tap Send Recovery Link. |
| Expected Result | Firebase should send a password reset email and the app should show a confirmation message. |
| Actual Result | Passed. The reset request was accepted and the application displayed a recovery email confirmation message. |

## Test Case 4: Profile Editing

Table 4-4: Verify user profile update

| Field | Detail |
|---|---|
| Test ID | E1-US5-TC1 |
| US ID | E1-US5 |
| Test Case Description | Verify that a user can update profile information such as display name. |
| Inputs | Open Profile screen, edit display name, and tap Update Profile. |
| Expected Result | Updated profile information should be saved in Firebase Realtime Database and shown again when the profile is reopened. |
| Actual Result | Passed. The updated display name was saved successfully and appeared correctly after reopening the profile screen. |

## Test Case 5: Avatar Selection

Table 4-5: Verify avatar selection saves with profile

| Field | Detail |
|---|---|
| Test ID | E1-US3-TC1 |
| US ID | E1-US3 |
| Test Case Description | Verify that the user can select an avatar from the avatar interface. |
| Inputs | Open Avatar Selection screen, choose an avatar option, and save the selection. |
| Expected Result | Selected avatar should be stored with the user profile and should remain selected when the user returns to the screen. |
| Actual Result | Passed. The selected avatar was saved with the user profile and remained visible after navigating back to the avatar screen. |

## Test Case 6: Generate Room Code

Table 4-6: Verify teacher room code generation

| Field | Detail |
|---|---|
| Test ID | E2-US1-TC1 |
| US ID | E2-US1 |
| Test Case Description | Verify that a teacher can generate a classroom session code. |
| Inputs | Login as Teacher and tap Generate Room Code or Create Session from the Teacher Dashboard. |
| Expected Result | A unique room code should be generated, displayed on the dashboard, and saved as an active session in Firebase Realtime Database. |
| Actual Result | Passed. A room code was generated, displayed to the teacher, and the active session record was created in Firebase. |

## Test Case 7: Join Session

Table 4-7: Verify student joins active session

| Field | Detail |
|---|---|
| Test ID | E2-US2-TC1 |
| US ID | E2-US2 |
| Test Case Description | Verify that a student can join a classroom session using a valid room code. |
| Inputs | Login as Student, enter an active room code, and tap Join Session. |
| Expected Result | The room code should be validated, the student should be added to the session participants list, and the VR classroom view should open. |
| Actual Result | Passed. The valid code was accepted, the student was added to the session participants, and the VR classroom screen was launched. |

## Test Case 8: Participant Roster

Table 4-8: Verify participant roster updates

| Field | Detail |
|---|---|
| Test ID | E5-US1-TC1 |
| US ID | E5-US1 |
| Test Case Description | Verify that the teacher can view the list of students who joined the active session. |
| Inputs | Teacher creates a session, one or more students join using the room code, and teacher opens/views the participant roster. |
| Expected Result | Joined students should appear in the participant list with their stored display names or user information. |
| Actual Result | Passed. Joined students appeared in the participant roster after successful session entry. |

## Test Case 9: Auto-Reconnect

Table 4-9: Verify reconnect handling after temporary network loss

| Field | Detail |
|---|---|
| Test ID | E2-US4-TC1 |
| US ID | E2-US4 |
| Test Case Description | Verify that the application handles a temporary network interruption during a session. |
| Inputs | Join an active session, temporarily disconnect internet, then reconnect internet. |
| Expected Result | The app should detect connection loss, keep the user in a recoverable state, and continue session data syncing when the network returns. |
| Actual Result | Passed. The app handled the temporary connection change and session data continued syncing after the network was restored. |

## Test Case 10: Mute All

Table 4-10: Verify teacher mute all control

| Field | Detail |
|---|---|
| Test ID | E5-US2-TC1 |
| US ID | E5-US2 |
| Test Case Description | Verify that the teacher can trigger the Mute All control for an active session. |
| Inputs | Teacher opens an active session dashboard and turns on the Mute All switch/control. |
| Expected Result | The session mute state should be updated in Firebase so connected clients can detect the changed mute status. |
| Actual Result | Passed. The mute state was updated successfully in the active session record and was available for connected clients. |

## Test Case 11: Raise Hand

Table 4-11: Verify student raise hand status

| Field | Detail |
|---|---|
| Test ID | E5-US5-TC1 |
| US ID | E5-US5 |
| Test Case Description | Verify that a student can raise hand during an active classroom session. |
| Inputs | Student joins a session and taps the Raise Hand button/control. |
| Expected Result | The student's raised hand status should update in Firebase and become visible to the teacher/session controls. |
| Actual Result | Passed. The student's raise hand status was saved in the participant record and appeared in the session data for teacher-side handling. |

## Test Case 12: VR Scene Rendering

Table 4-12: Verify VR classroom scene rendering

| Field | Detail |
|---|---|
| Test ID | E3-US1-TC1 |
| US ID | E3-US1 |
| Test Case Description | Verify that the classroom environment opens in VR headset-style view from the Android application. |
| Inputs | Join or launch the VR classroom from the Android app on a real Android phone. Move the phone left, right, up, and down while viewing through a mobile VR headset. |
| Expected Result | The VR classroom should open in landscape stereoscopic view, show the classroom environment in both eyes, and respond to phone/head movement using Android sensors. |
| Actual Result | Passed for Final 1 demo scope. The classroom panorama opened in split stereoscopic headset-style view, displayed the classroom environment, and responded to mobile sensor rotation. |

