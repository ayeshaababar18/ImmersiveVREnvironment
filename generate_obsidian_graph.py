import os

def create_node(directory, name, status, logic, related_nodes):
    filename = os.path.join(directory, f"{name.replace('/', '_').replace(':', '')}.md")
    
    related_links = "\n".join([f"- [[{node}]]" for node in related_nodes])
    
    content = f"""# {name}

**Status:** {status}

## Detailed Logic
{logic}

## Related Components & Features
{related_links}
"""
    with open(filename, "w", encoding="utf-8") as f:
        f.write(content)


def generate_graph():
    directory = r"E:\My Drive\Obsidian_System_Graph"
    if not os.path.exists(directory):
        os.makedirs(directory)

    # 1. Root & Architecture
    create_node(directory, "System Architecture", "Active", 
                "The overarching architecture of the Immersive VR Classroom. It consists of an Android Companion App for setup/management, a Unity VR App for the immersive experience, and Firebase as the backend for state sync and auth.",
                ["Android Companion App", "Unity VR App", "Firebase Backend"])

    create_node(directory, "Android Companion App", "✅ Built & functional",
                "The Java-based Android app used by Teachers to create and manage sessions, and by Students to enroll, join, and configure their profiles before jumping into VR.",
                ["Epic 1 - Auth and Profile", "Epic 2 - Session Management", "Epic 5 - Moderation Controls", "Firebase Backend", "Unity Bridge"])

    create_node(directory, "Unity VR App", "🟡 Partially built",
                "The C#-based Unity VR application where the actual virtual classroom takes place. It uses Google Cardboard XR for rendering and connects to Photon Fusion (multiplayer) and Agora (audio/video).",
                ["Epic 3 - VR Environment", "Epic 4 - Presentation Tools", "Photon Fusion", "Agora SDK", "Unity Bridge", "Google Cardboard XR"])

    create_node(directory, "Firebase Backend", "✅ Done",
                "Serves as the source of truth for the application. Uses Firebase Auth for user management and Firebase Realtime Database (RTDB) for session state, chat, and signaling.",
                ["Firebase Auth", "Firebase Realtime Database", "System Architecture"])

    create_node(directory, "Firebase Auth", "✅ Done",
                "Handles user registration, login (email/password), and password resets.",
                ["Firebase Backend", "Epic 1 - Auth and Profile"])

    create_node(directory, "Firebase Realtime Database", "✅ Done",
                "Stores user roles, profile data, active class sessions, participant rosters, and handles signaling for mute/unmute and kicking students.",
                ["Firebase Backend", "Epic 2 - Session Management", "Epic 5 - Moderation Controls"])

    create_node(directory, "Photon Fusion", "🟡 Partially — scripts exist, not fully wired",
                "Handles the real-time multiplayer synchronization of avatars and movements within the Unity VR App.",
                ["Unity VR App", "Multiplayer Sync"])

    create_node(directory, "Agora SDK", "❌ Not yet integrated (Priority 1)",
                "Provides Real-Time Engagement (RTE) for live audio streaming from the Teacher to the Students in VR, and screen sharing capabilities.",
                ["Unity VR App", "Live Audio in VR", "Teacher Screen Share"])

    create_node(directory, "Google Cardboard XR", "🟡 SDK Integrated",
                "Enables stereoscopic rendering (split-screen) and head-tracking using the smartphone's gyroscope.",
                ["Unity VR App", "Stereoscopic Rendering", "Gyroscope Head Tracking"])

    create_node(directory, "Unity Bridge", "✅ Done",
                "The mechanism (Android Intents) used to pass data (like room code and avatar selection) from the Android Companion App to the Unity VR App when launching into VR.",
                ["Android Companion App", "Unity VR App", "Avatar VR Sync"])

    # Epic 1: Auth & Profile
    create_node(directory, "Epic 1 - Auth and Profile", "✅ ~90% Complete",
                "Features related to user onboarding, authentication, role assignment, and profile customization.",
                ["User Registration", "User Login", "Role-Based Routing", "Profile Edit", "Avatar Selection"])

    create_node(directory, "User Registration", "✅ Done",
                "Users register with email, password, and select their role (Teacher/Student). Managed in `RegisterActivity.java`.",
                ["Epic 1 - Auth and Profile", "Firebase Auth"])

    create_node(directory, "User Login", "✅ Done",
                "Login with email/password with inline error UI. Handled in `LoginActivity.java`.",
                ["Epic 1 - Auth and Profile", "Firebase Auth", "Role-Based Routing"])

    create_node(directory, "Role-Based Routing", "✅ Done",
                "After login, the app reads the user's role from Firebase and routes them to either the Teacher Dashboard or Student Home.",
                ["Epic 1 - Auth and Profile", "User Login", "Firebase Realtime Database"])

    create_node(directory, "Profile Edit", "✅ Done",
                "Users can edit their name, department, and registration ID (`ProfileEditActivity.java`).",
                ["Epic 1 - Auth and Profile"])

    create_node(directory, "Avatar Selection", "✅ Done",
                "Users choose a 3D avatar in the Android app. Choices are saved to Firebase and mapped to Unity prefabs.",
                ["Epic 1 - Auth and Profile", "Avatar VR Sync"])

    create_node(directory, "Avatar VR Sync", "🟡 Partially Done",
                "Unity dynamically loads the correct skin based on Android Intent (`AvatarSelectionManager.cs`). However, currently not fully connected to the Android app selection.",
                ["Avatar Selection", "Unity Bridge", "Unity VR App"])


    # Epic 2: Session Management
    create_node(directory, "Epic 2 - Session Management", "✅ ~85% Complete",
                "Handles the lifecycle of a class session, from creation by a teacher to students joining and leaving.",
                ["Create Class", "Start Session", "Join Session", "Session Restoration", "Offline Detection"])

    create_node(directory, "Create Class", "✅ Done",
                "Teacher creates a class. Data is stored in `classes/{{classId}}` node in Firebase.",
                ["Epic 2 - Session Management", "Firebase Realtime Database"])

    create_node(directory, "Start Session", "✅ Done",
                "Teacher generates a 6-digit room code, saved to `sessions/{{code}}`. Sets `activeSessionCode`.",
                ["Epic 2 - Session Management", "Firebase Realtime Database"])

    create_node(directory, "Join Session", "✅ Done",
                "Student manually enters the code or auto-joins via 'Join Now' banner on class start.",
                ["Epic 2 - Session Management", "Firebase Realtime Database", "Participant Roster"])

    create_node(directory, "Session Restoration", "✅ Done",
                "Restores active session on app reopen using SharedPreferences.",
                ["Epic 2 - Session Management"])

    create_node(directory, "Offline Detection", "✅ Done",
                "Detects internet connection state via `NetworkUtils.isOnline()`.",
                ["Epic 2 - Session Management", "Auto-Reconnect (Pending)"])
                
    create_node(directory, "Auto-Reconnect (Pending)", "❌ Not done",
                "Requirement to auto-reconnect if the connection drops while in a session.",
                ["Offline Detection"])


    # Epic 3: VR Environment
    create_node(directory, "Epic 3 - VR Environment", "🟡 ~40% Complete",
                "The core 3D experience inside the headset.",
                ["Stereoscopic Rendering", "Gyroscope Head Tracking", "3D Classroom Model", "VR Navigation"])

    create_node(directory, "Stereoscopic Rendering", "🟡 SDK integrated",
                "Split-screen view via `Classroom360RuntimeSetup.cs`.",
                ["Epic 3 - VR Environment", "Google Cardboard XR"])

    create_node(directory, "Gyroscope Head Tracking", "🟡 Partially Done",
                "Tracking head movement to look around. Scripts exist in `ScaniversePhoneVR`.",
                ["Epic 3 - VR Environment", "Google Cardboard XR"])

    create_node(directory, "3D Classroom Model", "✅ Done",
                "The Scaniverse GLB model optimized in Unity Assets.",
                ["Epic 3 - VR Environment", "Unity VR App"])
                
    create_node(directory, "VR Navigation", "🚫 Cancelled",
                "Bluetooth controller movement and walk-around navigation in classroom were removed from the project scope.",
                ["Epic 3 - VR Environment"])


    # Epic 4: Presentation Tools
    create_node(directory, "Epic 4 - Presentation Tools", "🟡 ~15% Complete",
                "Tools for the teacher to present material to students in VR.",
                ["Teacher Screen Share", "Live Audio in VR", "Mute All Sync"])

    create_node(directory, "Teacher Screen Share", "🟡 Partial",
                "Teacher shares screen to VR projector. Android UI prepped, but needs Agora SDK integration.",
                ["Epic 4 - Presentation Tools", "Agora SDK"])

    create_node(directory, "Live Audio in VR", "❌ Not Done",
                "Live audio broadcasting from teacher to students, directional audio, and active speaker detection. Critical feature blocked by missing Agora SDK integration.",
                ["Epic 4 - Presentation Tools", "Agora SDK"])

    create_node(directory, "Mute All Sync", "🟡 Partial",
                "Syncs global mute state to VR (`FirebaseAudioMuteSync.cs`). Needs Agora to actually affect audio streams.",
                ["Epic 4 - Presentation Tools", "Moderation Controls", "Firebase Realtime Database"])


    # Epic 5: Moderation
    create_node(directory, "Epic 5 - Moderation Controls", "✅ ~75% Complete",
                "Tools for the teacher to maintain order in the virtual classroom.",
                ["Participant Roster", "Mute Controls", "Raise Hand", "Kick Student"])

    create_node(directory, "Participant Roster", "✅ Done",
                "Live list of participants in `TeacherSessionActivity`.",
                ["Epic 5 - Moderation Controls", "Join Session"])

    create_node(directory, "Mute Controls", "✅ Done",
                "Mute/unmute individual students, mute all, and late-joiner auto-mute using Firebase flags.",
                ["Epic 5 - Moderation Controls", "Mute All Sync"])
                
    create_node(directory, "Raise Hand", "✅ Done",
                "Students can raise their hand (`RaiseHandManager.cs`). Teacher receives notification.",
                ["Epic 5 - Moderation Controls", "Unity VR App"])

    create_node(directory, "Kick Student", "✅ Done / Needs VR Implementation",
                "Teacher Android kicks → Unity KickManager handles shutdown. Documented as P2 remaining feature in Unity.",
                ["Epic 5 - Moderation Controls", "Firebase Realtime Database", "Unity VR App"])


    print("Obsidian Graph nodes generated successfully in 'Obsidian_System_Graph' directory.")

if __name__ == '__main__':
    generate_graph()
