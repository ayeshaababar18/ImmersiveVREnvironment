**Final 1 Test Cases - Immersive VR Environment**  
**E1-US1: Registration**  
| | | | |  
|-|-|-|-|  
| **Test Case ID** | **Description** | **Input** | **Expected Output** |   
| TC1 | Verify successful registration with valid details. | Valid name, valid email, strong password, and selected role. | User account is created successfully, user profile is stored, and user is routed according to role. |   
| TC2 | Verify empty field rejection. | One or more required fields left empty. | Registration is blocked and required-field validation errors are shown. |   
| TC3 | Verify weak password validation. | Password shorter than required length or not meeting security rules. | Registration is blocked and weak password error is shown. |   
| TC4 | Verify duplicate email handling. | Email address already registered in Firebase Auth. | Registration fails gracefully and duplicate-email error is shown. |   
| TC5 | Verify button spam protection. | User taps register button repeatedly. | Only one registration request is processed and button/loading state prevents duplicate submissions. |   
   
**E1-US2: Secure Login**  
| | | | |  
|-|-|-|-|  
| **Test Case ID** | **Description** | **Input** | **Expected Output** |   
| TC6 | Verify successful login. | Registered email and correct password. | Login succeeds and user is redirected to the correct dashboard based on role. |   
| TC7 | Verify incorrect password rejection. | Registered email with wrong password. | Login is rejected and incorrect-password error is shown. |   
| TC8 | Verify unregistered email rejection. | Email address not registered in Firebase Auth. | Login is rejected and unregistered-user error is shown. |   
| TC9 | Verify timeout handling on network drop. | Valid credentials while network is unavailable or request times out. | Login fails gracefully, loading state ends, and network/timeout message is shown. |   
   
**E1-US3: Avatar UI**  
| | | | |  
|-|-|-|-|  
| **Test Case ID** | **Description** | **Input** | **Expected Output** |   
| TC10 | Verify avatar selection saves. | User selects an available avatar. | Selected avatar is saved and reflected in the UI. |   
| TC11 | Verify offline saving block. | User selects avatar while offline. | Save is blocked or queued safely, and offline error is shown. |   
| TC12 | Verify rapid model switching memory management. | User rapidly switches between avatar models. | App remains stable without crash, lag spike, or memory-related failure. |   
| TC13 | Verify avatar persistence across sessions. | User selects avatar, logs out, then logs back in. | Previously selected avatar is loaded again. |   
   
**E1-US4: Password Reset**  
| | | | |  
|-|-|-|-|  
| **Test Case ID** | **Description** | **Input** | **Expected Output** |   
| TC14 | Verify recovery email dispatch. | Registered valid email address. | Firebase password recovery email request is sent and success message is shown. |   
| TC15 | Verify bad email format block. | Invalid email format. | Request is blocked and email format validation error is shown. |   
| TC16 | Verify expired token rejection. | Expired or invalid reset token/link. | Reset attempt is rejected and expired-token error is shown. |   
   
**E1-US5: Profile Editing**  
| | | | |  
|-|-|-|-|  
| **Test Case ID** | **Description** | **Input** | **Expected Output** |   
| TC17 | Verify name update reflects in VR. | Valid updated display name. | Name is saved and synchronized for VR/user profile display. |   
| TC18 | Verify empty name field block. | Empty display name. | Save is blocked and empty-name validation error is shown. |   
| TC19 | Verify code input (XSS) is safe. | Name containing script/code-like input. | Input is handled safely as text or rejected according to validation rules; no executable code is stored/rendered. |   
| TC20 | Verify very long name shortening. | Name exceeding maximum allowed length. | Name is shortened, rejected, or validation error is shown according to app rules. |   
   
**E2-US1: Generate Room Code**  
| | | | |  
|-|-|-|-|  
| **Test Case ID** | **Description** | **Input** | **Expected Output** |   
| TC21 | Verify standard code generation. | Teacher taps generate room code. | A valid unique room code is generated and displayed. |   
| TC22 | Verify offline failure handling. | Teacher attempts generation while offline. | Generation fails gracefully and offline/network error is shown. |   
| TC23 | Verify concurrent generation uniqueness. | Multiple teachers generate codes at the same time. | Generated room codes remain unique and do not overwrite each other. |   
   
**E2-US2: Join Session**  
| | | | |  
|-|-|-|-|  
| **Test Case ID** | **Description** | **Input** | **Expected Output** |   
| TC24 | Verify active room entry. | Existing active room code. | Student successfully joins the active session. |   
| TC25 | Verify expired code rejection. | Expired or inactive room code. | Join is rejected and expired-code error is shown. |   
| TC26 | Verify lowercase handling. | Lowercase/alphabetic room code input. | Input is normalized or rejected gracefully according to numeric code rules. |   
| TC27 | Verify full room capacity rejection. | Valid room code for a full room. | Join is rejected and room-full error is shown. |   
   
**E2-US4: Auto-Reconnect**  
| | | | |  
|-|-|-|-|  
| **Test Case ID** | **Description** | **Input** | **Expected Output** |   
| TC31 | Verify bad connection smoothing. | Temporary unstable connection during session. | App maintains usable state and avoids unnecessary disconnect. |   
| TC32 | Verify quick drop recovery. | Short network drop then restore. | Student automatically reconnects to the same active session. |   
| TC33 | Verify long loss timeout. | Extended network loss. | Reconnect stops after timeout and user is informed. |   
| TC34 | Verify reconnect to closed class. | Network returns after teacher has closed the class. | App does not reconnect and informs user that class is closed. |   
   
**E3-US1: Scene Rendering**  
| | | | |  
|-|-|-|-|  
| **Test Case ID** | **Description** | **Input** | **Expected Output** |   
| TC42 | Verify standard room load. | Launch Unity VR classroom scene. | Standard classroom scene loads successfully. |   
| TC43 | Verify minimum graphics requirement. | Device meeting minimum graphics requirements. | Scene renders correctly without missing critical materials or objects. |   
| TC44 | Verify low memory fallback. | Launch scene under low-memory condition. | App uses fallback behavior or shows graceful failure without crash. |   
| TC45 | Verify smooth performance in crowded room. | Load room with many participants/assets. | Scene maintains acceptable frame rate and remains responsive. |   
   
**E5-US1: Participant Roster**  
| | | | |  
|-|-|-|-|  
| **Test Case ID** | **Description** | **Input** | **Expected Output** |   
| TC83 | Verify roster list opens. | Teacher opens participant roster. | Roster screen/list opens successfully. |   
| TC84 | Verify new student added. | New student joins active session. | Student appears in participant roster. |   
| TC85 | Verify disconnected student removed. | Student disconnects or leaves session. | Student is removed or marked disconnected in roster. |   
| TC86 | Verify scrollable list. | Roster contains more participants than visible area. | Roster scrolls smoothly and all participants can be viewed. |   
   
**E5-US2: Mute All**  
| | | | |  
|-|-|-|-|  
| **Test Case ID** | **Description** | **Input** | **Expected Output** |   
| TC87 | Verify global mute. | Teacher taps mute all. | All student microphones are muted. |   
| TC88 | Verify teacher mic bypass. | Teacher uses mute all while speaking. | Teacher microphone remains active or follows teacher-specific rule. |   
| TC89 | Verify student override block. | Muted student attempts to unmute while global mute is active. | Student override is blocked and muted state remains active. |   
| TC90 | Verify late joiner mute. | Student joins after mute all is enabled. | Late joiner is muted automatically. |   
   
**E5-US5: Raise Hand**  
| | | | |  
|-|-|-|-|  
| **Test Case ID** | **Description** | **Input** | **Expected Output** |   
| TC99 | Verify raise hand icon. | Student taps raise hand. | Raise-hand state is saved and icon/indicator appears for teacher. |   
| TC100 | Verify lower hand. | Student taps lower hand or toggles raised hand off. | Raise-hand state is cleared and indicator is removed. |   
| TC101 | Verify spamming block. | Student repeatedly taps raise/lower hand quickly. | App prevents excessive updates and remains stable. |   
| TC102 | Verify persistence for new teacher. | Teacher joins/reopens roster after student raised hand. | Raised-hand state is visible to the teacher. |   
   
