# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

This is a two-part VR classroom system:
- **`Teacher-Student-Android-App/`** — Android/Java companion app (Firebase Auth + Realtime DB)
- **`VR-Classroom-Unity-App/`** — Unity 3D VR application (Photon Fusion + Photon Voice 2 + XR Toolkit)

The Android app handles identity and session management; it launches the Unity app via an Android Intent when a teacher or student is ready to enter the VR classroom.

---

## Android App

### Build & Run
Open `Teacher-Student-Android-App/` in Android Studio. Ensure `app/google-services.json` is present (required for Firebase). Let Gradle sync, then build and run the `app` module on a device or emulator.

There are no automated test suites beyond the default JUnit/Espresso stubs. Manual testing steps are in `Teacher-Student-Android-App/docs/ANDROID_TESTING.md`.

### Architecture
- **Entry point**: `LoginActivity` (launcher activity). After login, reads `/users/{uid}/Role` from Firebase Realtime DB and routes to `TeacherDashboardActivity` or `StudentHomeActivity`.
- **Firebase Realtime DB schema**: Session data lives at `/sessions/{roomCode}/` with fields `teacherId`, `status`, `isMuted`, `createdAt`, and a `participants/{uid}` subtree containing `displayName`, `isMuted`, `raisedHand`, `joinedAt`. User roles live at `/users/{uid}/Name` and `/users/{uid}/Role`.
- **Room code flow**: Teacher generates a random 6-digit room code in `TeacherDashboardActivity`, which creates the session node in Firebase. Students enter the code in `JoinSessionActivity`, which writes their entry to `participants`.
- **Unity Intent Bridge**: `TeacherDashboardActivity.launchUnityApp()` and `UnityBridge.createLaunchIntent()` launch the Unity app via `getPackageManager().getLaunchIntentForPackage("com.cust.vrenvironment")`, passing `ROOM_CODE` and `USER_ID` as Intent extras.
- **Mute All**: The teacher's `SwitchMaterial` toggle writes `isMuted`, `mutedBy`, and `mutedAt` to `/sessions/{roomCode}/` in Firebase. Unity clients listen separately.
- **Auto-reconnect**: `ConnectionManager` is a singleton that uses exponential backoff (up to 30s) on the main thread. Activities call `startMonitoring()`/`stopMonitoring()` during their lifecycle.

---

## Unity VR App

### Build
From within the Unity Editor, run **BuildScript.BuildAndroid()** via `Assets → BuildScript → BuildAndroid`, or headlessly:

```
Unity.exe -batchmode -projectPath "VR-Classroom-Unity-App" -executeMethod BuildScript.BuildAndroid -quit
```

Output APK: `builds/VR-Classroom.apk`. The build uses scene `Assets/Scenes/SampleScene.unity`.

### Play-Mode Testing (Editor)
`AndroidIntentReceiver` detects `Application.platform != RuntimePlatform.Android` and automatically mocks `SharedRoomCode = "123456"` and `SharedAvatarID = 0`, so the networking flow runs in Play Mode without a device.

### Architecture

**Intent → Network flow:**
1. `AndroidIntentReceiver` (runs at scene start) extracts `ROOM_CODE` and `AVATAR_ID` from the Android Intent and stores them in static properties.
2. `FusionConnectionManager` reads `AndroidIntentReceiver.SharedRoomCode` in `Start()` and calls `StartGame()`.
3. Teachers join as `GameMode.Host`; students join as `GameMode.Client`. Session name = room code string.
4. On `OnPlayerJoined`, the server spawns the `PlayerPrefab` (a `NetworkObject`) at a staggered position. `VRNetworkPlayer.Spawned()` checks `HasStateAuthority` to enable/disable the local camera, `AudioListener`, XR controllers, and Photon Voice recording.

**Classroom NetworkBehaviour singletons** (all use `HasStateAuthority` = teacher/host):
- `ParticipantManager` — Networked roster (`NetworkDictionary<PlayerRef, NetworkString<_32>>`, capacity 50). Students without state authority call `RPC_RequestAddPlayer` to ask the host to write to the roster.
- `AudioManager` — `TriggerMuteAll()` sends `RPC_MuteAllClients` (StateAuthority → All). Actual Photon Voice mute integration is a TODO stub.
- `RaiseHandManager` — Students call `RPC_RaiseHand` (All → StateAuthority); teacher-side UI update is a TODO stub.

**Auto-reconnect**: On `OnDisconnectedFromServer`, `FusionConnectionManager` waits 3 seconds then calls `StartGame()` with the stored room name and role.

**Avatar selection**: `AvatarSelectionManager` cycles through `avatarPrefabs[]` and saves the chosen index to `PlayerPrefs` under key `"SelectedAvatarID"`. `AndroidIntentReceiver.SharedAvatarID` is the integer passed from Android.

**UI system**: `UITheme` (ScriptableObject) + `ThemeApplier` drive consistent colors/fonts. `UIFader` animates panel transitions. `ToastSlider` and `ToastSlider`-based `ShowToast` in `AuthManager` dispatch to the main thread via `UnityMainThreadDispatcher` (required because Firebase SDK callbacks arrive on background threads).

**Namespaces**: `ImmersiveVREnvironment.Network`, `ImmersiveVREnvironment.Classroom`, `ImmersiveVREnvironment.Avatar`. Top-level Assets scripts (`AuthManager`, `AndroidIntentReceiver`, etc.) use no namespace.

---

## Cross-App Contract

| Detail | Value |
|--------|-------|
| Unity app package | `com.cust.vrenvironment` |
| Android app package | `com.fyp.vrenvironment` |
| Intent extra: room code | `"ROOM_CODE"` (String) |
| Intent extra: user id | `"USER_ID"` (String) |
| Intent extra: avatar id | `"AVATAR_ID"` (int) |
| Firebase project | `immersivevrclassroom-default-rtdb.firebaseio.com` |
| Min Android SDK | 24 (Android 7.0) |

> **Note**: `UNITY_INTEGRATION.md` lists package `com.fyp.vrclassroom3d`, but the actual code in both `UnityBridge.java` and `TeacherDashboardActivity.java` uses `com.cust.vrenvironment`. Trust the code.
