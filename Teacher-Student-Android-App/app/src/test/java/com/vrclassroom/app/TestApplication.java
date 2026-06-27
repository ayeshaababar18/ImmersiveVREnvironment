package com.vrclassroom.app;

import android.app.Application;
import com.google.firebase.FirebaseApp;

/**
 * Custom Application class used specifically by Robolectric tests to initialize Firebase
 * before any activity under test is created.
 */
public class TestApplication extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        if (FirebaseApp.getApps(this).isEmpty()) {
            FirebaseApp.initializeApp(this);
        }
    }
}
