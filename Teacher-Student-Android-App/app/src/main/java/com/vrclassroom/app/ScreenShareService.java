package com.vrclassroom.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import io.agora.rtc2.ChannelMediaOptions;
import io.agora.rtc2.Constants;
import io.agora.rtc2.IRtcEngineEventHandler;
import io.agora.rtc2.RtcEngine;
import io.agora.rtc2.RtcEngineConfig;
import io.agora.rtc2.video.ScreenCaptureParameters;

public class ScreenShareService extends Service {
    private static final String TAG = "ScreenShareService";
    private static final String CHANNEL_ID = "ScreenShareChannel";
    private static final int NOTIFICATION_ID = 1;

    // Use the same App ID as Unity
    private static final String APP_ID = "e7f456dfef764cab9c2af9e918adb6fe";
    
    private RtcEngine rtcEngine;
    private String roomCode;

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && intent.getAction() != null) {
            if (intent.getAction().equals("STOP_SERVICE")) {
                stopScreenShare();
                stopSelf();
                return START_NOT_STICKY;
            }
        }

        roomCode = intent != null ? intent.getStringExtra("roomCode") : "default_room";

        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("Screen Sharing")
                .setContentText("Your screen is being shared to the VR Classroom")
                .setSmallIcon(R.drawable.ic_launcher) // Make sure you have this icon
                .build();

        startForeground(NOTIFICATION_ID, notification);
        
        initAgoraEngineAndJoinChannel();

        return START_NOT_STICKY;
    }

    private void initAgoraEngineAndJoinChannel() {
        try {
            RtcEngineConfig config = new RtcEngineConfig();
            config.mContext = getApplicationContext();
            config.mAppId = APP_ID;
            config.mEventHandler = new IRtcEngineEventHandler() {
                @Override
                public void onJoinChannelSuccess(String channel, int uid, int elapsed) {
                    Log.i(TAG, "Joined channel: " + channel);
                }
            };
            
            rtcEngine = RtcEngine.create(config);
            rtcEngine.enableVideo();
            rtcEngine.enableAudio();

            // Setup Screen Capture
            ScreenCaptureParameters screenCaptureParameters = new ScreenCaptureParameters();
            screenCaptureParameters.captureVideo = true;
            screenCaptureParameters.captureAudio = true;
            rtcEngine.startScreenCapture(screenCaptureParameters);

            ChannelMediaOptions options = new ChannelMediaOptions();
            options.clientRoleType = Constants.CLIENT_ROLE_BROADCASTER;
            options.publishScreenTrack = true;
            options.publishScreenCaptureAudio = true;
            options.publishCameraTrack = false;
            options.publishMicrophoneTrack = true;
            
            rtcEngine.joinChannel("", roomCode, 0, options);

        } catch (Exception e) {
            Log.e(TAG, "Error initializing Agora engine", e);
        }
    }

    private void stopScreenShare() {
        if (rtcEngine != null) {
            rtcEngine.stopScreenCapture();
            rtcEngine.leaveChannel();
            RtcEngine.destroy();
            rtcEngine = null;
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        stopScreenShare();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "Screen Share Service",
                    NotificationManager.IMPORTANCE_LOW
            );
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }
}
