# Chapter 3: System Design

This chapter explains the system design of the Immersive VR Classroom system. It describes the software architecture, data model, database structure, workflow of the major features, and third-party dependencies used in the application. The system is designed as an Android-based classroom platform supported by Firebase services and a mobile VR classroom viewer.

## 3.1 Class Diagram
This class diagram represents the architecture of an Android-based immersive VR education application. It consists of 9 classes organized across authentication, role-based dashboards, and utility layers.

<img width="1396" height="1336" alt="class" src="https://github.com/user-attachments/assets/9f8e7c70-2e78-421d-975a-1109ead2650d" />

## 3.2 Software Architecture

The Immersive VR Classroom system follows a layered architecture. The purpose of using layered architecture is to separate user interface, application control, business rules, data access, and external services. This separation makes the system easier to understand, maintain, test, and extend.

The application is mainly divided into five layers: Presentation Layer, Application/Controller Layer, Business Logic Layer, Data Access Layer, and Data/External Services Layer.

### 3.2.1 Presentation Layer

The Presentation Layer contains all screens that are directly used by the teacher and student. It includes the login screen, registration screen, forgot password screen, profile screen, avatar selection screen, teacher dashboard, student home screen, join session screen, participant roster view, and VR classroom screen.

This layer is responsible for displaying information and collecting input from the user. For example, when a student enters a room code, the input is taken from the Join Session screen. When a teacher creates a classroom session, the action starts from the Teacher Dashboard. This layer does not directly handle database operations or complex decision-making.

### 3.2.2 Application / Controller Layer

The Application or Controller Layer connects the user interface with the internal logic of the system. It receives actions from the Presentation Layer and forwards them to the correct feature logic.

For example, the login controller receives email and password from the login screen and sends them to the authentication logic. The session controller handles room code generation and room code validation. The VR launch controller opens the VR classroom screen after successful session entry.

### 3.2.3 Business Logic Layer

The Business Logic Layer contains the main rules of the system. It decides how the system should behave based on user input and current data.

This layer includes authentication rules, role-based routing, registration validation, password reset validation, room code generation, session validation, participant management, mute all control, raise hand control, auto-reconnect handling, and VR scene loading logic.

For example, when a student enters a room code, this layer checks whether the session exists and whether it is active. If the session is valid, the student is allowed to join. If the session is invalid or ended, the system rejects the request.

### 3.2.4 Data Access Layer

The Data Access Layer manages communication between the application logic and data sources. It contains Firebase Authentication access, Firebase Realtime Database access, repositories, and local asset loading.

This layer is responsible for reading and writing user profiles, roles, sessions, room codes, participant records, mute states, raise hand states, and VR assets. It prevents the rest of the application from directly depending on Firebase queries or local file loading logic.

### 3.2.5 Data / External Services Layer

The Data and External Services Layer contains the actual services and resources used by the system. This includes Firebase Authentication, Firebase Realtime Database, Android local assets, the classroom panorama, the optimized 3D model asset, and Android device sensors.

Firebase Authentication stores user login accounts. Firebase Realtime Database stores application data such as users, classroom sessions, participants, mute status, and raise hand status. Android local assets store the classroom environment files. Device sensors provide phone movement data for the VR classroom screen.

### 3.2.6 Layered Architecture Diagram

Figure 3-1 shows the layered architecture of the Immersive VR Classroom system.

```mermaid
flowchart TB
    L1["Presentation Layer<br/>Login, Registration, Teacher Dashboard, Student Home, Join Session, Profile, Avatar, VR Screen"]
    L2["Application / Controller Layer<br/>Auth Controllers, Session Controllers, Profile Controller, VR Launch Controller"]
    L3["Business Logic Layer<br/>Authentication Rules, Role Routing, Room Code Validation, Participant Logic, Mute All, Raise Hand, Reconnect, VR Mode"]
    L4["Data Access Layer<br/>Firebase Auth Access, Database Manager, User Repository, Session Repository, Participant Repository, Local Asset Loader"]
    L5["Data / External Services Layer<br/>Firebase Authentication, Firebase Realtime Database, Android Assets, Classroom Panorama, 3D Model, Device Sensors"]

    L1 --> L2
    L2 --> L3
    L3 --> L4
    L4 --> L5
```
## 3.3 Data Modeling

The system uses Firebase Realtime Database, which follows a NoSQL JSON tree structure. The main data entities of the system are User, Session, Participant, and VR Asset. The data is organized in a way that supports real-time updates between teacher and student devices.

### 3.3.1 Main Data Entities

The `User` entity stores information about each registered teacher or student. It includes user ID, name, email, role, and avatar selection.

The `Session` entity stores information about an active classroom session. It includes room code, teacher ID, session status, mute state, creation time, and participant records.

The `Participant` entity represents a student who has joined a classroom session. It stores student ID, display name, mute status, raised hand status, and connection state.

The `VR Asset` entity represents local classroom assets used for the immersive environment. These assets include the 360 classroom image and optimized 3D model files.

### 3.3.2 Entity Relationship Description

One user can be a teacher or a student. A teacher can create many classroom sessions, but each session is created by one teacher. A session can have many participants. A student can join a session as a participant. Each participant belongs to one session.

The VR classroom screen uses local assets and sensor data to render the classroom environment. The VR screen is opened after the session is validated successfully.

### 3.3.3 Entity Relationship Diagram

Figure 3-2 shows the entity relationship of the system.

```mermaid
erDiagram
    USER {
        string userId
        string name
        string email
        string role
        string avatar
    }

    SESSION {
        string roomCode
        string teacherId
        string status
        boolean isMuted
        long createdAt
    }

    PARTICIPANT {
        string participantId
        string name
        boolean isMuted
        boolean raisedHand
        string connectionState
    }

    VR_ASSET {
        string assetId
        string assetType
        string filePath
    }

    USER ||--o{ SESSION : creates
    SESSION ||--o{ PARTICIPANT : contains
    USER ||--o{ PARTICIPANT : joins_as
    VR_ASSET ||--o{ SESSION : supports
```

### 3.3.4 Firebase Database Schema

Firebase Realtime Database stores the system data in a JSON-like node structure. The main root nodes are `users` and `sessions`.

The `users` node stores profile and role information for each registered user. The `sessions` node stores active classroom sessions and their participants.

```json
{
  "users": {
    "uid_001": {
      "name": "Ali Khan",
      "email": "ali@example.com",
      "role": "Teacher",
      "avatar": "avatar_01"
    },
    "uid_002": {
      "name": "Ayesha",
      "email": "ayesha@example.com",
      "role": "Student",
      "avatar": "avatar_02"
    }
  },
  "sessions": {
    "ABC123": {
      "roomCode": "ABC123",
      "teacherId": "uid_001",
      "status": "active",
      "isMuted": false,
      "createdAt": 1710000000000,
      "participants": {
        "uid_002": {
          "name": "Ayesha",
          "isMuted": false,
          "raisedHand": true,
          "connectionState": "online"
        }
      }
    }
  }
}
```
 
This schema allows the teacher dashboard to monitor participants, control mute state, and view raised hands. It also allows students to join sessions using a room code and remain connected with the correct classroom session.

## 3.4 Workflow Diagrams

Workflow diagrams describe how the major features of the system work from start to end. The system includes workflows for registration, login, password reset, profile editing, avatar selection, teacher session creation, student session joining, participant roster, mute all, raise hand, auto-reconnect, and VR classroom rendering.

### 3.4.1 Overall System Workflow

The overall workflow starts when the user opens the application. The user can register, login, or reset password. After login, the system checks the role. Teachers are sent to the teacher dashboard, while students are sent to the student home screen. Teachers can create sessions and manage controls. Students can enter room codes and join the VR classroom.

```mermaid
flowchart TD
    A["Open Application"] --> B{"User has account?"}
    B -- "No" --> C["Register Account"]
    C --> D["Login"]
    B -- "Yes" --> D
    D --> E{"Role?"}
    E -- "Teacher" --> F["Teacher Dashboard"]
    E -- "Student" --> G["Student Home"]
    F --> H["Generate Room Code"]
    H --> I["Manage Session Controls"]
    G --> J["Enter Room Code"]
    J --> K{"Valid Active Session?"}
    K -- "No" --> L["Show Error Message"]
    K -- "Yes" --> M["Join Session"]
    M --> N["Open VR Classroom"]
```

### 3.4.2 Registration Workflow

The registration workflow allows a new teacher or student to create an account. The system validates the fields, creates the account in Firebase Authentication, saves the user profile in Firebase Realtime Database, and then allows the user to login.

```mermaid
flowchart TD
    A["Open Registration Screen"] --> B["Enter Name, Email, Password, Role"]
    B --> C{"Fields Valid?"}
    C -- "No" --> D["Show Validation Error"]
    C -- "Yes" --> E["Create Account in Firebase Authentication"]
    E --> F{"Account Created?"}
    F -- "No" --> G["Show Registration Error"]
    F -- "Yes" --> H["Save User Profile in Database"]
    H --> I["Show Account Created Message"]
    I --> J["Open Login Screen"]
```

### 3.4.3 Login and Role-Based Routing Workflow

The login workflow authenticates a user using Firebase Authentication. After successful login, the system reads the user role from the database. The teacher is routed to the teacher dashboard, while the student is routed to the student home screen.

```mermaid
flowchart TD
    A["Open Login Screen"] --> B["Enter Email and Password"]
    B --> C["Tap Sign In"]
    C --> D{"Credentials Valid?"}
    D -- "No" --> E["Show Invalid Login Message"]
    D -- "Yes" --> F["Read User Role from Database"]
    F --> G{"User Role"}
    G -- "Teacher" --> H["Open Teacher Dashboard"]
    G -- "Student" --> I["Open Student Home Screen"]
```

### 3.4.4 Generate Room Code Workflow

The generate room code workflow allows the teacher to create a classroom session. The system generates a unique code, stores session data in Firebase, and displays the code to the teacher.

```mermaid
flowchart TD
    A["Teacher Opens Dashboard"] --> B["Tap Create Session"]
    B --> C["Generate Room Code"]
    C --> D["Create Session Record in Firebase"]
    D --> E{"Session Saved?"}
    E -- "No" --> F["Show Connection Error"]
    E -- "Yes" --> G["Display Room Code"]
    G --> H["Enable Participant Roster and Session Controls"]
```

### 3.4.5 Join Session and VR Launch Workflow

The join session workflow allows a student to enter a classroom using a valid room code. The system checks the session status, adds the student to the participant list, and opens the VR classroom screen.

```mermaid
flowchart TD
    A["Student Opens Join Session Screen"] --> B["Enter Room Code"]
    B --> C["Normalize Room Code"]
    C --> D["Check Session in Firebase"]
    D --> E{"Session Active?"}
    E -- "No" --> F["Show Invalid or Expired Code Message"]
    E -- "Yes" --> G["Add Student to Participants"]
    G --> H["Launch VR Classroom Screen"]
    H --> I["Render Classroom View"]
```

### 3.4.6 Participant Roster Workflow

The participant roster workflow allows the teacher to view students who have joined the session. When a student joins, the participant record is updated in Firebase and the roster is refreshed.

```mermaid
flowchart TD
    A["Teacher Opens Participant Roster"] --> B["Listen to Session Participants"]
    B --> C{"New Participant Update?"}
    C -- "No" --> B
    C -- "Yes" --> D["Read Participant Data"]
    D --> E["Update Roster List"]
    E --> B
```

### 3.4.7 Mute All Workflow

The mute all workflow allows the teacher to update the mute state of the classroom. The teacher changes the mute state from the dashboard, and Firebase stores the updated value for connected clients.

```mermaid
flowchart TD
    A["Teacher Opens Session Controls"] --> B["Tap Mute All"]
    B --> C["Update isMuted Value in Firebase"]
    C --> D["Connected Clients Read Mute State"]
    D --> E["Student Audio State Updated"]
```

### 3.4.8 Raise Hand Workflow

The raise hand workflow allows a student to request teacher attention. The student taps the Raise Hand control, and the participant record is updated in Firebase. The teacher side can read the updated value and show the raised hand status.

```mermaid
flowchart TD
    A["Student Joins Session"] --> B["Tap Raise Hand"]
    B --> C["Update raisedHand Value in Participant Record"]
    C --> D["Teacher Roster Reads Updated Value"]
    D --> E["Raised Hand Indicator Displayed"]
    E --> F["Student Can Lower Hand"]
    F --> G["raisedHand Set to False"]
```

### 3.4.9 VR Scene Rendering Workflow

The VR scene rendering workflow starts after the user enters the VR classroom. The application loads the classroom environment, initializes the renderer, splits the view into two eye screens, and updates the viewing direction using Android sensors.

```mermaid
flowchart TD
    A["Open VR Classroom Screen"] --> B["Load Classroom Asset"]
    B --> C["Initialize OpenGL Renderer"]
    C --> D["Create Left and Right Eye Views"]
    D --> E["Read Android Sensor Rotation"]
    E --> F["Update Camera Direction"]
    F --> G["Render Classroom Scene"]
    G --> E
```

## 3.5 Third-Party Dependencies

The system uses third-party services and platform libraries to support authentication, realtime data syncing, Android development, and VR rendering.

### 3.5.1 Firebase Authentication

Firebase Authentication is used for user registration, login, and password reset. It allows the system to securely manage teacher and student accounts without developing a custom authentication server. It also provides built-in email and password authentication support.

### 3.5.2 Firebase Realtime Database

Firebase Realtime Database is used to store application data in a real-time NoSQL database. It stores users, roles, classroom sessions, room codes, participants, mute state, and raise hand state. It also allows teacher and student screens to receive updated data quickly.

### 3.5.3 Android SDK

The Android SDK provides the core libraries required to develop the mobile application. It supports activities, layouts, intents, sensors, lifecycle handling, and device compatibility.

### 3.5.4 Android Studio

Android Studio is used as the main integrated development environment. It provides code editing, XML layout editing, Gradle build support, debugging tools, emulator support, and APK generation.

### 3.5.5 Gradle

Gradle is used as the build automation tool for the Android project. It manages dependencies, compiles the project, and generates the APK file for installation and testing.

### 3.5.6 OpenGL ES

OpenGL ES is used for rendering the VR classroom screen on Android devices. It allows the application to display the classroom environment in a split-screen stereoscopic format suitable for mobile VR headset viewing.

### 3.5.7 Android Sensors

Android device sensors are used to detect phone movement and orientation. The VR classroom viewer uses this sensor data to update the user's viewing direction, allowing the user to look around the classroom environment by moving the phone.

### 3.5.8 Local Android Assets

Local Android assets are used to store the classroom environment files inside the application. These assets include the 360-degree classroom image and optimized model resources. Storing these files locally allows the VR classroom screen to load quickly without requiring a separate download during the demo.

## 3.6 Activity Diagrams

### 3.6.1

<img width="962" height="934" alt="image" src="https://github.com/user-attachments/assets/0dd4958f-76ae-4efe-ba28-c791a59da0b2" />

### 3.6.2

<img width="962" height="699" alt="image" src="https://github.com/user-attachments/assets/29c97862-5837-475e-952d-a373b504f655" />

### 3.6.3

<img width="962" height="1110" alt="image" src="https://github.com/user-attachments/assets/49efb89d-fea8-4303-b8d0-0a2cc39e4cdc" />

### 3.6.4

<img width="962" height="914" alt="image" src="https://github.com/user-attachments/assets/4d4aa283-5c50-4610-8ce0-41b3c6e2ba5d" />

## 3.7 Workflow diagram

### 3.7.1 Registration-login-password reset-role selection

<img width="4503" height="8192" alt="Untitled diagram-2026-06-25-232343" src="https://github.com/user-attachments/assets/c8b683ea-ac1b-498f-8c85-07446c8cadcd" />

### 3.7.2 Session Generate-Network Error-Mute All

<img width="4199" height="8192" alt="Untitled diagram-2026-06-26-001757" src="https://github.com/user-attachments/assets/44010885-e1ea-44e3-8d10-0d1f6d35e8f2" />

### 3.7.3 Session join

```mermaid
%%{init: {'theme': 'base', 'themeVariables': {'primaryColor': '#4f46e5', 'primaryTextColor': '#ffffff', 'primaryBorderColor': '#3730a3', 'lineColor': '#4f46e5', 'edgeLabelBackground': '#ffffff', 'fontSize': '14px'}}}%%

flowchart TD
    classDef process   fill:#4f46e5,stroke:#3730a3,color:#fff
    classDef decision  fill:#7c3aed,stroke:#5b21b6,color:#fff
    classDef terminal  fill:#1e1b4b,stroke:#4f46e5,color:#fff
    classDef error     fill:#dc2626,stroke:#991b1b,color:#fff
    classDef success   fill:#059669,stroke:#047857,color:#fff
    classDef sensor    fill:#0369a1,stroke:#075985,color:#fff
    classDef reconnect fill:#b45309,stroke:#92400e,color:#fff

    START(["Student Opens Join Session Screen"]):::terminal

    J1["Enter Room Code"]:::process
    J2["Trim Spaces from Code"]:::process
    J3{"Code is 6 Digits?"}:::decision
    J4["Show Invalid Room Code Error"]:::error

    J5["Check Session in Firebase"]:::process
    J6{"Session Exists?"}:::decision
    J7["Show Room Not Found Error"]:::error

    J8{"User Authenticated?"}:::decision
    J9["Show Not Authenticated Error"]:::error

    J10{"Session Status Active or Waiting?"}:::decision
    J11["Show Room Expired Error"]:::error

    J12{"Room Full? Participants >= Max 30"}:::dec
    J13["Show Room Full Error"]:::error

    J14["Fetch User Profile from Firebase DB"]:::process
    J15["Resolve Display Name"]:::process
    J16["Write Participant Data to Firebase"]:::process
    J17{"Data Written Successfully?"}:::decision
    J18["Show Join Failed Error"]:::error

    J19["Save Room Code to SharedPreferences"]:::process
    J20["Attach Mute State Listener on Session"]::
    J21["UnityBridge createLaunchIntent()"]:::process
    J22["Pack Intent Extras ROOM_CODE USER_ID USER
    J23{"Unity App Installed?"}:::decision
    J24["Show App Not Installed Error"]:::error
    J25["Launch VrScaniverseActivity"]:::process

    V1["Screen Setup Fullscreen Landscape 60 FPS"]:::process
    V2["Register Android Rotation Vector Sensor"]:
    V3["Create Camera Rig FOV 75 Stereo Both Eyes"]:::process
    V4["Load 360 Classroom Skybox Asset"]:::proces
    V5["Read Phone Rotation Before Every Render"]:::sensor
    V6{"Native Sensor Available?"}:::decision
    V7["Use Native Android Rotation Vector"]:::sensor
    V8["Use Fallback Attitude Sensor"]:::sensor
    V9["Apply Rotation to Camera Rig"]:::process
    V10(["VR Classroom Rendering at 60 FPS"]):::su

    RC1{"Connection Lost?"}:::decision
    ANDROID_RC["Android ConnectionManager startMonitoring()"]:::reconnect
    RC2["Exponential Backoff 2s to Max 30s"]:::rec
    RC3["Retry Firebase Connection"]:::reconnect
    RC4{"Reconnected?"}:::decision
    UNITY_RC["Unity OnDisconnectedFromServer"]:::reconnect
    RC5["Wait 3 Seconds"]:::reconnect
    RC6["AttemptReconnect StartGame Same RoomCode"]:::reconnect
    RC7{"Fusion Session Rejoined?"}:::decision

    START --> J1 --> J2 --> J3
    J3 -->|No| J4 --> J1
    J3 -->|Yes| J5 --> J6
    J6 -->|No| J7 --> J1
    J6 -->|Yes| J8
    J8 -->|No| J9 --> J1
    J8 -->|Yes| J10
    J10 -->|No| J11 --> J1
    J10 -->|Yes| J12
    J12 -->|Yes| J13 --> J1
    J12 -->|No| J14 --> J15 --> J16 --> J17
    J17 -->|No| J18 --> J1
    J17 -->|Yes| J19 --> J20 --> J21 --> J22 --> J
    J23 -->|No| J24
    J23 -->|Yes| J25
    J25 --> V1 --> V2 --> V3 --> V4 --> V5 --> V6
    V6 -->|Yes| V7 --> V9
    V6 -->|No| V8 --> V9
    V9 --> V10
    V10 -->|Sensor Loop| V5
    V10 --> RC1
    RC1 -->|No| V10
    RC1 -->|Yes Android| ANDROID_RC --> RC2 --> RC
    RC4 -->|Yes| J19
    RC4 -->|No| RC2
    RC1 -->|Yes Unity| UNITY_RC --> RC5 --> RC6 --> RC7
    RC7 -->|Yes| V10
    RC7 -->|No| RC5

## 3.7 Chapter Summary

This chapter presented the design of the Immersive VR Classroom system. The system follows layered architecture to separate the user interface, controllers, business logic, data access, and external services. The data model is based on users, sessions, participants, and VR assets. Firebase Realtime Database stores the system data in a JSON-like structure.

The workflow diagrams describe the main system processes, including registration, login, room creation, session joining, participant roster updates, mute all, raise hand, and VR scene rendering. The chapter also explained the third-party services and libraries used in the project, including Firebase Authentication, Firebase Realtime Database, Android SDK, Gradle, OpenGL ES, and Android sensors.

Overall, the system design supports secure user access, real-time classroom session management, teacher-student interaction, and mobile VR classroom viewing.

