# Chapter 3: System Design

This chapter explains the design of the Immersive VR Classroom system. The system is designed as a mobile Android application connected with Firebase services and a Unity-based 3D VR classroom module. The Android application manages authentication, roles, profiles, room codes, participants, and classroom controls. The Unity module renders the optimized 3D classroom model and provides the immersive VR environment for mobile headset viewing.

## 3.1 Software Architecture

The system follows a layered architecture. Layered architecture is used so that the user interface, application control, business rules, data access, and external services remain separate. This makes the system easier to understand, maintain, test, and extend.

The system contains five main layers: Presentation Layer, Application/Controller Layer, Business Logic Layer, Data Access Layer, and Data/External Services Layer.

### 3.1.1 Presentation Layer

The Presentation Layer contains all screens and visual interfaces used by teachers and students. It includes the login screen, registration screen, forgot password screen, profile screen, avatar selection screen, teacher dashboard, student home screen, join session screen, participant roster, classroom control interface, and Unity VR classroom screen.

This layer is responsible for displaying information and collecting user input. For example, when a teacher creates a session, the action begins from the Teacher Dashboard. When a student enters a room code, the input begins from the Join Session screen. This layer does not directly perform Firebase operations or complex business decisions.

### 3.1.2 Application / Controller Layer

The Application or Controller Layer receives user actions from the Presentation Layer and forwards them to the correct logic. It controls the application flow between screens and modules.

Examples of this layer include authentication controllers, profile controllers, session controllers, participant controllers, and VR launch controllers. When a student enters a valid room code, the controller validates the session and launches the Unity VR classroom module.

### 3.1.3 Business Logic Layer

The Business Logic Layer contains the system rules and decision-making logic. It includes registration validation, login validation, role-based routing, password reset validation, profile update rules, avatar selection, room code generation, room code validation, participant joining, mute all control, raise hand control, reconnect handling, and VR classroom launch logic.

For example, when a student enters a room code, the business logic checks whether the session exists and whether it is active. If the session is valid, the student is added to the participant list and the VR classroom module is launched. If the session is invalid, an error message is displayed.

### 3.1.4 Data Access Layer

The Data Access Layer handles communication with Firebase and local assets. It prevents the rest of the application from directly depending on Firebase queries or local file loading.

This layer reads and writes user profiles, roles, session data, room codes, participant records, mute status, raise hand status, and avatar data. It also supports loading local VR assets and passing required session information to the Unity module.

### 3.1.5 Data / External Services Layer

The Data and External Services Layer contains Firebase Authentication, Firebase Realtime Database, Android device services, local assets, and the Unity VR environment. Firebase Authentication handles user accounts. Firebase Realtime Database stores user and session data. Unity renders the optimized 3D classroom model. Android device sensors and mobile VR support are used for headset-based viewing.

### 3.1.6 Layered Architecture Diagram

```mermaid
flowchart TB
    A["Presentation Layer<br/>Login, Registration, Profile, Avatar, Teacher Dashboard, Student Home, Join Session, VR Screen"]
    B["Application / Controller Layer<br/>Auth Controller, Profile Controller, Session Controller, Participant Controller, VR Launch Controller"]
    C["Business Logic Layer<br/>Validation, Role Routing, Room Code Logic, Join Session Logic, Mute All, Raise Hand, Reconnect, VR Launch"]
    D["Data Access Layer<br/>Firebase Auth Access, Database Manager, User Repository, Session Repository, Participant Repository, Asset Bridge"]
    E["Data / External Services Layer<br/>Firebase Authentication, Firebase Realtime Database, Android Sensors, Unity 3D Model, Local Assets"]

    A --> B
    B --> C
    C --> D
    D --> E
```

## 3.2 Software Design

The system is divided into Android application classes, Firebase-related data classes, and Unity VR classes. The Android application handles login, registration, session creation, session joining, profile management, avatar selection, participant control, and launching the Unity VR classroom. The Unity module handles the optimized 3D classroom scene, VR camera rig, lighting, and mobile VR rendering.

### 3.2.1 Main Classes

The `User` class represents a registered teacher or student. It contains user ID, name, email, role, and avatar information.

The `Teacher` and `Student` classes represent role-based users. A teacher can create and manage sessions, while a student can join sessions and interact using classroom controls.

The `ClassSession` class represents an active classroom session. It contains room code, teacher ID, session status, mute state, creation time, and participants.

The `Participant` class represents a student inside a classroom session. It contains participant ID, display name, mute status, raised hand status, and connection state.

The `AuthManager` class handles registration, login, logout, and password reset operations using Firebase Authentication.

The `SessionManager` class handles room code generation, session creation, session validation, and session state updates.

The `ProfileManager` class handles user profile and avatar updates.

The `UnityBridge` class prepares and launches the Unity VR classroom application from the Android application. If the Unity APK is installed, it launches the Unity package. If it is not available, the system can fall back to the native Android VR activity.

The `VrScaniverseActivity` class is the Android fallback VR viewer. The main 3D model direction is handled through Unity, while this fallback keeps the Android demo flow safe if the Unity APK is not installed.

The Unity-side scene contains `VR Camera Rig`, `Main Camera`, `CardboardVrRuntime`, `Optimized Classroom Model`, `Soft Directional Light`, and scene configuration scripts.

### 3.2.2 Class Diagram

```mermaid
classDiagram
    class User {
        +String userId
        +String name
        +String email
        +String role
        +String avatar
    }

    class Teacher {
        +createSession()
        +muteAll()
        +viewRoster()
    }

    class Student {
        +joinSession()
        +raiseHand()
        +openVRClassroom()
    }

    class ClassSession {
        +String roomCode
        +String teacherId
        +String status
        +Boolean isMuted
        +Long createdAt
    }

    class Participant {
        +String participantId
        +String name
        +Boolean isMuted
        +Boolean raisedHand
        +String connectionState
    }

    class AuthManager {
        +registerUser()
        +loginUser()
        +sendPasswordReset()
    }

    class ProfileManager {
        +updateProfile()
        +saveAvatar()
    }

    class SessionManager {
        +generateRoomCode()
        +createSession()
        +verifyRoomCode()
        +addParticipant()
    }

    class UnityBridge {
        +createLaunchIntent()
    }

    class UnityVRScene {
        +loadOptimizedModel()
        +initializeCameraRig()
        +renderVRView()
    }

    User <|-- Teacher
    User <|-- Student
    Teacher "1" --> "many" ClassSession : creates
    Student "1" --> "many" Participant : joins as
    ClassSession "1" --> "many" Participant : contains
    AuthManager --> User : manages
    ProfileManager --> User : updates
    SessionManager --> ClassSession : manages
    UnityBridge --> UnityVRScene : launches
```

## 3.3 Data Modeling / Database Design

The system uses Firebase Realtime Database, which stores data in a NoSQL JSON tree structure. Since Firebase is not a relational database, the database diagram represents the logical node structure and relationships between stored data objects.

The main data nodes are `users` and `sessions`. The `users` node stores profile and role information. The `sessions` node stores classroom session information, room codes, mute state, and participant records.

### 3.3.1 Logical Data Entities

The `User` entity stores registered user information including name, email, role, and avatar.

The `Session` entity stores classroom session information including room code, teacher ID, active/ended status, mute state, and creation time.

The `Participant` entity stores joined student information inside a session including name, mute status, raise hand status, and connection state.

The `VR Asset` entity represents the optimized 3D model and texture used by the Unity VR classroom.

### 3.3.2 Database Diagram

```mermaid
flowchart TD
    Root["Firebase Realtime Database"]

    Root --> Users["users"]
    Users --> UID["userId"]
    UID --> UName["name"]
    UID --> UEmail["email"]
    UID --> URole["role: Teacher / Student"]
    UID --> UAvatar["avatar"]

    Root --> Sessions["sessions"]
    Sessions --> RoomCode["roomCode"]
    RoomCode --> TeacherId["teacherId"]
    RoomCode --> Status["status: active / ended"]
    RoomCode --> Muted["isMuted"]
    RoomCode --> CreatedAt["createdAt"]
    RoomCode --> Participants["participants"]

    Participants --> PUID["participantId"]
    PUID --> PName["name"]
    PUID --> PMuted["isMuted"]
    PUID --> PRaised["raisedHand"]
    PUID --> PConnection["connectionState"]
```

### 3.3.3 Firebase JSON Structure

```json
{
  "users": {
    "uid_001": {
      "name": "Teacher Name",
      "email": "teacher@example.com",
      "role": "Teacher",
      "avatar": "avatar_01"
    },
    "uid_002": {
      "name": "Student Name",
      "email": "student@example.com",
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
          "name": "Student Name",
          "isMuted": false,
          "raisedHand": true,
          "connectionState": "online"
        }
      }
    }
  }
}
```

## 3.4 Workflow Diagrams

Workflow diagrams show how the main features operate step by step. The system includes workflows for registration, login, password reset, profile editing, avatar selection, teacher session creation, student joining, participant roster, mute all, raise hand, reconnect handling, and Unity VR classroom rendering.

### 3.4.1 Overall System Workflow

```mermaid
flowchart TD
    A["Open Application"] --> B{"User Registered?"}
    B -- "No" --> C["Register Account"]
    C --> D["Login"]
    B -- "Yes" --> D
    D --> E{"Role"}
    E -- "Teacher" --> F["Teacher Dashboard"]
    E -- "Student" --> G["Student Home"]
    F --> H["Create Classroom Session"]
    H --> I["Generate Room Code"]
    I --> J["Manage Participants and Controls"]
    G --> K["Enter Room Code"]
    K --> L{"Session Valid?"}
    L -- "No" --> M["Show Error Message"]
    L -- "Yes" --> N["Join Session"]
    N --> O["Launch Unity VR Classroom"]
```

### 3.4.2 Registration Workflow

```mermaid
flowchart TD
    A["Open Registration Screen"] --> B["Enter Name, Email, Password, Role"]
    B --> C{"Input Valid?"}
    C -- "No" --> D["Show Validation Message"]
    C -- "Yes" --> E["Create Firebase Authentication Account"]
    E --> F{"Account Created?"}
    F -- "No" --> G["Show Registration Error"]
    F -- "Yes" --> H["Save User Profile in Database"]
    H --> I["Show Account Created Message"]
```

### 3.4.3 Login Workflow

```mermaid
flowchart TD
    A["Open Login Screen"] --> B["Enter Email and Password"]
    B --> C["Authenticate with Firebase"]
    C --> D{"Credentials Valid?"}
    D -- "No" --> E["Show Login Error"]
    D -- "Yes" --> F["Read User Role"]
    F --> G{"Role"}
    G -- "Teacher" --> H["Open Teacher Dashboard"]
    G -- "Student" --> I["Open Student Home"]
```

### 3.4.4 Generate Room Code Workflow

```mermaid
flowchart TD
    A["Teacher Opens Dashboard"] --> B["Tap Create Session"]
    B --> C["Generate Unique Room Code"]
    C --> D["Create Session in Firebase"]
    D --> E{"Session Saved?"}
    E -- "No" --> F["Show Connection Error"]
    E -- "Yes" --> G["Display Room Code"]
    G --> H["Enable Roster and Controls"]
```

### 3.4.5 Join Session and Unity VR Launch Workflow

```mermaid
flowchart TD
    A["Student Opens Join Session Screen"] --> B["Enter Room Code"]
    B --> C["Normalize Room Code"]
    C --> D["Check Session in Firebase"]
    D --> E{"Session Active?"}
    E -- "No" --> F["Show Invalid or Expired Code"]
    E -- "Yes" --> G["Add Student to Participants"]
    G --> H["Launch Unity VR Classroom APK"]
    H --> I["Load Optimized 3D Classroom Model"]
    I --> J["Display VR Camera View"]
```

### 3.4.6 Participant Roster Workflow

```mermaid
flowchart TD
    A["Teacher Opens Roster"] --> B["Listen to Participants Node"]
    B --> C{"Participant Data Changed?"}
    C -- "No" --> B
    C -- "Yes" --> D["Read Updated Participants"]
    D --> E["Refresh Roster UI"]
    E --> B
```

### 3.4.7 Mute All Workflow

```mermaid
flowchart TD
    A["Teacher Opens Session Controls"] --> B["Tap Mute All"]
    B --> C["Update isMuted in Firebase"]
    C --> D["Connected Clients Read Mute State"]
    D --> E["Student Audio State Updated"]
```

### 3.4.8 Raise Hand Workflow

```mermaid
flowchart TD
    A["Student Joins Session"] --> B["Tap Raise Hand"]
    B --> C["Update raisedHand in Participant Record"]
    C --> D["Teacher Roster Reads Updated Value"]
    D --> E["Raised Hand Indicator Displayed"]
    E --> F["Student Can Lower Hand"]
    F --> G["raisedHand Set to False"]
```

### 3.4.9 Unity Scene Rendering Workflow

```mermaid
flowchart TD
    A["Launch Unity VR Module"] --> B["Load Optimized 3D Classroom Model"]
    B --> C["Apply Texture and Mobile Material"]
    C --> D["Initialize VR Camera Rig"]
    D --> E["Apply Lighting and Scene Settings"]
    E --> F["Build Android VR Output"]
    F --> G["Run on Mobile VR Headset"]
```

## 3.5 Third-Party Dependencies

Firebase Authentication is used to manage registration, login, and password reset.

Firebase Realtime Database is used to store users, roles, classroom sessions, room codes, participants, mute state, and raise hand state.

Android Studio is used to develop and build the Android application.

Unity 2021.3 is used to create the 3D VR classroom module.

Google Cardboard XR Plugin is used to support mobile VR headset rendering.

OpenGL ES and Android graphics support are used to render the VR classroom on mobile devices.

Gradle is used to build the Android application and Unity Android output.

Android device sensors are used for headset movement and orientation support.

## 3.6 Chapter Summary

This chapter presented the system design of the Immersive VR Classroom system. The system uses layered architecture, a class-level software design, Firebase database modeling, workflow diagrams, and third-party dependency descriptions. The Android application manages authentication, profiles, sessions, participants, and classroom controls, while Unity provides the optimized 3D VR classroom environment. This design supports secure access, classroom session management, teacher-student interaction, and mobile VR viewing.

