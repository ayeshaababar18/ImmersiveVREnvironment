# Project Title
**Immersive VR Environment: A Cross-Platform Virtual Classroom System**

## 1. Project Overview and Vision
The **Immersive VR Environment** is an advanced, cross-platform educational application designed to bridge the gap between traditional distance learning and physical classroom interactions. As remote education becomes increasingly prevalent, standard video-conferencing tools often suffer from a lack of immersion and student engagement. This project solves that problem by providing a fully interactive, 3D virtual classroom where students and teachers can interact in real-time. 

The system consists of two primary applications working in tandem: a **2D Android Companion Application** for seamless user onboarding and session management, and an **Immersive 3D Unity VR Application** where the actual virtual learning takes place. 

## 2. Target Audience and Roles
The system is designed for two specific roles, each with tailored functionalities:
*   **Teachers (Hosts):** Educators who require a controlled environment to deliver lectures. They have administrative privileges over the virtual room, allowing them to manage the session, view the participant roster, and control classroom acoustics.
*   **Students (Clients):** Learners who join the virtual lecture. They are provided with tools to customize their virtual presence and interact with the teacher without disrupting the flow of the class.

## 3. Core Modules and Functionalities

### A. Identity and Profile Management (Android Module)
The gateway to the system is the Android application, which handles all pre-session configurations securely. 
*   **Secure Authentication:** Users register and log in using Firebase Authentication. The system enforces strong passwords and handles password recovery.
*   **Role-Based Routing:** Upon login, the system identifies the user's role and routes them to a role-specific dashboard.
*   **Profile Editing:** Users can update their display names, which are later synchronized to their VR avatars.

### B. Session Management Module
To ensure secure and private classrooms, the system uses a numeric code-based room mechanism.
*   **Room Generation:** Teachers can generate a unique, randomized Room Code via their Android dashboard. This code acts as the key to the virtual classroom and is stored securely in the Firebase Realtime Database.
*   **Session Joining:** Students enter the provided Room Code into their app. The system validates the code against the database, ensuring the room exists and has not reached maximum capacity, before granting access.

### C. Immersive VR Environment (Unity 3D Module)
Once a session is established, the user transitions to the VR headset to enter the 3D environment.
*   **Scene Rendering:** The system loads a highly optimized, interactive 3D lecture hall. It features realistic desks for students and a presentation stage for the teacher.
*   **Avatar System:** Users can select different 3D avatars to represent themselves. The system synchronizes avatar head movements and rotations over the network using XR interactions, giving users a true sense of physical presence.
*   **Spatial Audio:** Leveraging Photon Voice 2, the system provides real-time spatial audio. This means the volume and direction of a user's voice change dynamically based on their physical distance and location in the 3D room, closely mimicking real-world acoustics.

### D. Classroom Interaction and Control Module
To maintain order and facilitate communication within the VR space, several interaction tools were implemented:
*   **Participant Roster:** The teacher has access to a live 3D UI panel that lists all currently connected students.
*   **Raise Hand Feature:** If a student has a question, they can toggle a "Raise Hand" button on their VR controller. This sends a network signal that highlights their name on the teacher’s roster, allowing the teacher to address them without the student shouting over the microphone.
*   **Global Mute (Mute All):** To prevent classroom disruptions or background noise, the teacher possesses a "Mute All" command. When triggered, this sends an override signal across the network, forcibly disabling the microphone input of all student clients.

### E. Network Resilience Module
Virtual reality requires highly stable connections to prevent motion sickness and disconnections.
*   **Auto-Reconnect System:** The system constantly monitors the network state. If a user experiences a temporary network drop, the application enters a fail-safe loop, automatically attempting to reconnect the user to their active session without crashing or forcing them back to the login screen.

## 4. Technology Stack
The project leverages industry-standard tools to achieve high performance and low latency:
*   **Frontend / UI:** Android Studio (Java/Kotlin) for the 2D mobile application.
*   **Game Engine / VR:** Unity 3D Engine, utilizing the XR Interaction Toolkit for VR headset compatibility and physics interactions.
*   **Backend & Database:** Firebase Authentication (for security) and Firebase Realtime Database/Firestore (for session data storage).
*   **Multiplayer Networking:** Photon Fusion (for high-speed state synchronization of avatars and movements).
*   **Voice Communication:** Photon Voice 2 (for low-latency, spatial VoIP integration).
