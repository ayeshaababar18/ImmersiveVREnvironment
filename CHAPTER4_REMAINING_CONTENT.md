# Chapter 4: Software Development

This chapter describes the development approach, coding standards, development environment, implemented software modules, VR scene assets, and minimum software requirements of the Immersive VR Classroom system. The system is developed as an Android-based classroom application supported by Firebase services and a mobile VR classroom viewer. The implementation focuses on authentication, role-based access, classroom session management, participant handling, teacher controls, student interaction, and VR classroom rendering.

## 4.1 Coding Standards

The Immersive VR Classroom system follows consistent coding standards to keep the application readable, maintainable, and easier to extend. The Android application is developed using Java, XML layouts, Firebase services, and Android platform APIs. The code structure is organized according to application responsibilities so that user interface logic, Firebase communication, session handling, and VR rendering are kept in separate modules.

Class names are written in PascalCase, such as `StudentHomeActivity`, `TeacherDashboardActivity`, and `VrScaniverseActivity`. Method names and variable names are written in camelCase, such as `verifyRoomCode`, `createSession`, `roomCode`, and `currentUserId`. Constant values are written in uppercase where required. This naming style helps identify the purpose of classes, methods, variables, and fixed configuration values.

The system uses meaningful names for activities, functions, and database references. For example, the function responsible for validating a classroom code is named `verifyRoomCode`, while the function responsible for opening the VR classroom is named `launchVRClassroom`. This improves code readability and makes the implementation easier to understand during maintenance.

Input validation is applied before performing important operations. For example, registration fields are checked before account creation, login credentials are checked before authentication, and room codes are validated before allowing a student to join a classroom session. This prevents invalid data from being sent to Firebase and improves system stability.

Firebase database paths are kept structured and meaningful. User data is stored under the `users` node, while classroom session data is stored under the `sessions` node. Each session contains information such as room code, teacher ID, session status, mute state, and participant records. This database structure makes it easier for the Android application to read and update data in real time.

Error handling is included in important operations such as registration, login, password reset, session creation, and room joining. If an operation fails, the application displays a user-friendly message instead of crashing. This improves the reliability of the system and gives clear feedback to the user.

The VR rendering module is kept separate from the normal 2D application flow. The 2D Android application handles login, dashboard, profile, and session management, while the VR activity handles the immersive classroom display. This separation supports the layered architecture of the system and makes the application easier to upgrade later.

## 4.2 Development Environment

The Immersive VR Classroom system is developed using Android Studio as the main development environment. Android Studio provides project management, code editing, Gradle build support, emulator/device testing, and debugging tools required for Android application development.

Java is used as the main programming language for the Android application logic. Java is used to implement authentication, profile management, session generation, joining sessions, participant roster updates, teacher controls, student interaction, Firebase communication, and the VR classroom activity.

XML is used for designing the Android user interfaces. The login screen, registration screen, teacher dashboard, student home screen, join session screen, profile screen, avatar interface, and other 2D application screens are designed using Android XML layouts. These layouts define the structure and visual arrangement of buttons, text fields, lists, and other interface elements.

Firebase Authentication is used for secure account management. It handles user registration, login, and password reset. This allows the system to authenticate teachers and students without building a custom authentication server.

Firebase Realtime Database is used as the main backend database. It stores user profiles, roles, classroom sessions, room codes, participant records, mute state, and raise hand state. The realtime nature of Firebase allows the teacher and student sides of the application to receive updated session information quickly.

Gradle is used as the build system for the Android project. It manages dependencies, compiles the application, and generates the Android APK. The APK can then be installed and tested on Android mobile devices.

Android device sensors are used for the VR classroom viewer. The VR module uses phone rotation data to update the classroom view according to head movement. This allows the user to look around the classroom scene while using a mobile VR headset.

OpenGL ES is used for rendering the VR classroom environment. The application renders a 360-degree classroom view in a stereoscopic split-screen format suitable for mobile VR headset viewing. This approach keeps the VR scene lightweight for mobile devices.

The system is tested on Android devices because mobile sensors and headset-style viewing cannot be judged accurately on a desktop emulator alone. A real Android phone is required to test motion tracking, orientation behavior, and VR viewing comfort.

## 4.4 3D/2D Objects, Terrain, and Scene Management

The system uses both 2D Android interface elements and VR classroom scene assets. The 2D part of the application is used for account handling, dashboards, session management, profile editing, avatar selection, and classroom controls. The VR part of the application is used to display the immersive classroom environment.

The main 2D objects include buttons, text fields, role selection controls, profile fields, participant list items, room code display elements, and classroom control buttons. These elements allow teachers and students to interact with the system in a simple and structured way.

The teacher dashboard contains the controls required to create and manage a classroom session. It includes room code generation, participant roster display, VR launch option, and session control options such as mute all. This screen acts as the teacher's control panel.

The student side contains the student home screen and join session screen. The student enters a room code, the application validates the code, and then the student is added to the active classroom session. After successful joining, the VR classroom view is opened.

The profile and avatar screens are used for user personalization. The user can update profile information and select an avatar. The selected avatar value is stored with the user profile so that it can be reused in future sessions.

The VR classroom scene uses a 360-degree classroom image as the main environment. This image is placed inside a virtual spherical view so that the user can look around the classroom by moving the phone. The scene is displayed in landscape mode with separate left-eye and right-eye views for mobile VR headset usage.

The VR view is designed as a lightweight mobile rendering solution. Instead of loading a very heavy full 3D environment during the main demo flow, the system uses an optimized classroom panorama to provide a stable immersive viewing experience on Android devices. This improves performance and reduces the risk of lag, black screens, or device overheating.

The original scanned 3D classroom model is treated as an extended 3D asset option. It can be used in later development for a deeper 3D environment, but the mobile VR classroom view currently prioritizes performance and stability by using the optimized 360-degree classroom scene.

Scene management is handled by launching the VR activity from the 2D Android application after the user joins or opens a classroom session. The VR activity loads the classroom asset, initializes the renderer, splits the screen for both eyes, and uses device sensors to update the viewing direction. This creates the feeling of being inside the classroom environment while keeping the system suitable for mobile hardware.

## 4.5 Software Minimum Requirements

The Immersive VR Classroom system requires both software and hardware support to run properly. Since the application includes Firebase communication, Android screens, and a VR classroom viewer, the target device must support the required Android and graphics features.

The minimum operating system requirement is Android 8.0 or above. This version provides stable support for modern Android APIs, Firebase integration, and OpenGL-based rendering.

The device should have at least 3 GB RAM for smoother operation. The normal 2D application can work on lower memory devices, but the VR classroom viewer performs better when enough memory is available for graphics rendering and image texture loading.

The device should support OpenGL ES 2.0 or above. OpenGL support is required for rendering the VR classroom environment. A device without proper graphics support may not display the VR classroom correctly.

The device should include motion sensors such as gyroscope, accelerometer, or rotation vector sensor. These sensors are required for head movement tracking in the VR classroom viewer. Without motion sensors, the user may still see the classroom scene, but natural headset movement will not work properly.

The application requires a stable internet connection for Firebase Authentication and Firebase Realtime Database. Internet access is needed for registration, login, password reset, session creation, room joining, participant updates, mute state updates, and raise hand status syncing.

The teacher and student devices should both have the Android application installed. The teacher creates a classroom session and shares the generated room code, while students use the room code to join the session.

For VR viewing, the student or teacher should use a mobile VR headset compatible with a landscape Android phone. The phone should be inserted into the headset after opening the VR classroom screen. The stereoscopic split-screen view is intended for headset viewing, not normal handheld viewing.

The development system requires Android Studio, Java Development Kit, Gradle, Firebase project configuration, and an Android device for testing. Android Studio is used to build and install the APK, while Firebase provides the backend services.

Table 4-47: Minimum Software and Hardware Requirements

| Requirement Type | Minimum Requirement |
|---|---|
| Operating System | Android 8.0 or above |
| Programming Platform | Android Studio with Java support |
| Backend Service | Firebase Authentication and Firebase Realtime Database |
| Graphics Support | OpenGL ES 2.0 or above |
| RAM | Minimum 3 GB recommended |
| Sensors | Gyroscope, accelerometer, or rotation vector sensor |
| Internet | Required for authentication and realtime session syncing |
| Display Mode | Landscape mode for VR classroom viewer |
| VR Hardware | Mobile VR headset for stereoscopic viewing |
| Build Tool | Gradle |

## 4.6 Chapter Summary

This chapter presented the software development details of the Immersive VR Classroom system. The coding standards explain how the code is organized and written consistently. The development environment describes the tools and technologies used to build the system, including Android Studio, Java, Firebase, Gradle, OpenGL ES, and Android sensors.

The chapter also describes the 2D and VR scene components used in the system. The 2D application handles authentication, dashboards, profile management, session handling, and classroom controls. The VR classroom viewer displays the classroom environment in a stereoscopic headset-style view and responds to phone movement through Android sensors.

The minimum requirements define the Android version, memory, graphics support, sensors, internet connection, and VR headset needs for running the system properly. These requirements ensure that the application can support both normal classroom management features and the immersive VR classroom experience.

