# Unity Integration Contract

This document describes the minimal Intent contract and Firebase schema required
for the Android app to interoperate with the Unity VR application.

## Intent Contract
- Package: `com.fyp.vrclassroom3d`
- Launch Intent extras:
  - `ROOM_CODE` (string): 6-digit room code
  - `USER_ID` (string): Firebase UID of the joining user

Android will call the Unity app via `getPackageManager().getLaunchIntentForPackage(...)`
and include the extras above. Unity is expected to read these at startup.

## Firebase Realtime DB Schema (minimal)

```
/sessions/{roomCode}/
    teacherId: string
    status: string
    isMuted: boolean
    createdAt: long
    participants:
        {uid}:
            displayName: string
            isMuted: boolean
            raisedHand: boolean
            joinedAt: long
```

Clients (Android and Unity) should listen to `/sessions/{roomCode}/participants` and
`/sessions/{roomCode}/isMuted` for realtime updates.

## Notes
- Unity project should include Firebase SDK (or otherwise subscribe to DB changes).
- If Unity cannot directly connect to Firebase, Android will act as a bridge by
  launching Unity with initial extras and sending further updates via Broadcasts
  or a small local socket — discuss preference if needed.
