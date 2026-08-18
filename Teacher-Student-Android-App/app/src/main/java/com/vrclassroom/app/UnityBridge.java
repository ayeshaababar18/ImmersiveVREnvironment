package com.vrclassroom.app;

import android.content.Context;
import android.content.Intent;

/**
 * UnityBridge
 *
 * Student-only gateway into the Unity VR application. Teachers intentionally
 * remain in TeacherSessionActivity, which is the native 2D control console.
 */
public class UnityBridge {

    public static final String UNITY_PACKAGE = "com.vrclassroom.unity3d";
    public static final String EXTRA_ROOM_CODE = "ROOM_CODE";
    public static final String EXTRA_USER_ID = "USER_ID";
    public static final String EXTRA_USER_ROLE = "USER_ROLE";
    public static final String EXTRA_IS_TEACHER = "IS_TEACHER";
    public static final String EXTRA_CONNECTED_TEACHER = "CONNECTED_TEACHER";
    public static final String EXTRA_AVATAR_ID = "AVATAR_ID";
    public static final String EXTRA_FIREBASE_CUSTOM_TOKEN = "FIREBASE_CUSTOM_TOKEN";

    public static Intent createLaunchIntent(Context ctx, String roomCode, String userId) {
        return createLaunchIntent(ctx, roomCode, userId, false);
    }

    public static Intent createLaunchIntent(Context ctx, String roomCode, String userId, boolean isTeacher) {
        return createLaunchIntent(ctx, roomCode, userId, isTeacher, "", "Avatar Alpha");
    }

    public static Intent createLaunchIntent(Context ctx, String roomCode, String userId, boolean isTeacher,
                                            String connectedTeacher, String avatarName) {
        return createLaunchIntent(ctx, roomCode, userId, isTeacher, connectedTeacher, avatarName, "");
    }

    public static Intent createLaunchIntent(Context ctx, String roomCode, String userId, boolean isTeacher,
                                            String connectedTeacher, String avatarName,
                                            String firebaseCustomToken) {
        if (isTeacher) {
            // The project scope uses Android as the teacher console; a teacher
            // must never become a VR/Fusion participant or multiplayer host.
            return null;
        }
        Intent launchIntent = ctx.getPackageManager().getLaunchIntentForPackage(UNITY_PACKAGE);
        if (launchIntent == null) {
            return null;
        }

        launchIntent.putExtra(EXTRA_ROOM_CODE, roomCode);
        launchIntent.putExtra(EXTRA_USER_ID, userId);
        launchIntent.putExtra(EXTRA_USER_ROLE, "student");
        launchIntent.putExtra(EXTRA_IS_TEACHER, false);
        launchIntent.putExtra(EXTRA_CONNECTED_TEACHER, connectedTeacher == null ? "" : connectedTeacher);
        launchIntent.putExtra(EXTRA_AVATAR_ID, avatarName);
        launchIntent.putExtra(EXTRA_FIREBASE_CUSTOM_TOKEN,
                firebaseCustomToken == null ? "" : firebaseCustomToken);
        return launchIntent;
    }
}
