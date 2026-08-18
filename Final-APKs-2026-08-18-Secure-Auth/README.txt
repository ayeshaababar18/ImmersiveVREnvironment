IMMERSIVE VR CLASSROOM - SECURE AUTH BUILD (2026-08-18)

APK 1: Teacher-Student-Classroom-v1.1.apk
Package: com.fyp.vrenvironment
Purpose: Native 2D Android teacher console and student lobby.
SHA-256: 87A1BB41C82BD8E9F4EDFDA20AA9BE1FE74826424C02B6BA69AEF668515A046E

APK 2: Student-VR-Classroom-v1.1.apk
Package: com.vrclassroom.unity3d
Purpose: Student-only stereoscopic VR classroom.
SHA-256: 4142C41FCC62E3DF8F47A4593F886D0514AFB70D6F04BF31C0962A31D134A1AF

INSTALLATION
1. Install both APKs on a student's Android phone.
2. Teachers install only Teacher-Student-Classroom-v1.1.apk.
3. Sign in and join/start a class in the Android app.
4. Students open VR only with the Android app's Enter VR Classroom button.
5. Do not launch the Unity APK directly; it requires the authenticated classroom Intent.

SERVER REQUIREMENT
Deploy the createUnityToken Cloud Function and database.rules.json from
Teacher-Student-Android-App before testing the secure VR launch.

VALIDATION
- Android unit tests: 84 passed, 0 failed.
- Android debug build: successful.
- Android signed release build: successful.
- Unity C# compilation and Android IL2CPP build: successful.
- Both APK signatures: verified with APK Signature Scheme v2.
