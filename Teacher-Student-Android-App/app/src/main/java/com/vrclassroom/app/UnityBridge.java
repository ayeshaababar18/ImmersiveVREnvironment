package com.vrclassroom.app;

import android.content.Context;
import android.content.Intent;

/**
 * UnityBridge
 *
 * Helper that creates Intents to launch the Unity VR application and encodes
 * the expected extras for ROOM_CODE and USER_ID.
 */
public class UnityBridge {

    public static final String UNITY_PACKAGE = "com.vrclassroom.unity3d";
    public static final String EXTRA_ROOM_CODE = "ROOM_CODE";
    public static final String EXTRA_USER_ID = "USER_ID";
    public static final String EXTRA_USER_ROLE = "USER_ROLE";
    public static final String EXTRA_IS_TEACHER = "IS_TEACHER";
    public static final String EXTRA_CONNECTED_TEACHER = "CONNECTED_TEACHER";
    public static final String EXTRA_AVATAR_ID = "AVATAR_ID";

    public static Intent createLaunchIntent(Context ctx, String roomCode, String userId) {
        return createLaunchIntent(ctx, roomCode, userId, false);
    }

    public static Intent createLaunchIntent(Context ctx, String roomCode, String userId, boolean isTeacher) {
        return createLaunchIntent(ctx, roomCode, userId, isTeacher, "", "Avatar Alpha");
    }

    public static Intent createLaunchIntent(Context ctx, String roomCode, String userId, boolean isTeacher,
                                            String connectedTeacher, String avatarName) {
        Intent launchIntent = ctx.getPackageManager().getLaunchIntentForPackage(UNITY_PACKAGE);
        if (launchIntent == null) {
            return null;
        }

        launchIntent.putExtra(EXTRA_ROOM_CODE, roomCode);
        launchIntent.putExtra(EXTRA_USER_ID, userId);
        launchIntent.putExtra(EXTRA_USER_ROLE, isTeacher ? "teacher" : "student");
        launchIntent.putExtra(EXTRA_IS_TEACHER, isTeacher);
        launchIntent.putExtra(EXTRA_CONNECTED_TEACHER, connectedTeacher == null ? "" : connectedTeacher);
        launchIntent.putExtra(EXTRA_AVATAR_ID, avatarName);
        return launchIntent;
    }
}
