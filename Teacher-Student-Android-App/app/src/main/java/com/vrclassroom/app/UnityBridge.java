package com.vrclassroom.app;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;

/**
 * UnityBridge
 *
 * Helper that creates Intents to launch the Unity VR application and encodes
 * the expected extras for ROOM_CODE and USER_ID.
 */
public class UnityBridge {

    public static final String UNITY_PACKAGE = "com.cust.vrenvironment";
    public static final String EXTRA_ROOM_CODE = "ROOM_CODE";
    public static final String EXTRA_USER_ID = "USER_ID";

    public static Intent createLaunchIntent(Context ctx, String roomCode, String userId) {
        PackageManager pm = ctx.getPackageManager();
        Intent launchIntent = pm.getLaunchIntentForPackage(UNITY_PACKAGE);
        if (launchIntent == null) return null;
        launchIntent.putExtra(EXTRA_ROOM_CODE, roomCode);
        launchIntent.putExtra(EXTRA_USER_ID, userId);
        return launchIntent;
    }
}
