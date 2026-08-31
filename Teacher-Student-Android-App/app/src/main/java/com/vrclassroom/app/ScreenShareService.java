package com.vrclassroom.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import io.agora.rtc2.ChannelMediaOptions;
import io.agora.rtc2.Constants;
import io.agora.rtc2.IRtcEngineEventHandler;
import io.agora.rtc2.RtcEngine;
import io.agora.rtc2.RtcEngineConfig;
import io.agora.rtc2.ScreenCaptureParameters;

/**
 * Foreground classroom broadcast used by the teacher's 2D Android console.
 * The teacher publishes microphone audio for the whole lesson and can add or
 * remove a screen-share track without ever entering the Unity VR application.
 */
public class ScreenShareService extends Service {
    public static final String ACTION_START_BROADCAST = "com.vrclassroom.action.START_BROADCAST";
    public static final String ACTION_SET_MIC_MUTED = "com.vrclassroom.action.SET_MIC_MUTED";
    public static final String ACTION_START_SCREEN_SHARE = "com.vrclassroom.action.START_SCREEN_SHARE";
    public static final String ACTION_STOP_SCREEN_SHARE = "com.vrclassroom.action.STOP_SCREEN_SHARE";
    public static final String ACTION_STOP_BROADCAST = "com.vrclassroom.action.STOP_BROADCAST";
    public static final String EXTRA_ROOM_CODE = "roomCode";
    public static final String EXTRA_MUTED = "muted";
    public static final String EXTRA_AGORA_TOKEN = "agoraToken";

    private static final String TAG = "TeacherBroadcast";
    private static final String CHANNEL_ID = "TeacherClassroomBroadcast";
    private static final int NOTIFICATION_ID = 1001;
    private static final String APP_ID = "4c1115e9ae774391b2b8f2472e10446c";

    private RtcEngine rtcEngine;
    private DatabaseReference sessionRef;
    private String roomCode;
    private String agoraToken;
    private boolean microphoneMuted;
    private boolean screenSharing;
    private boolean screenShareStarting;
    private boolean broadcastStopped;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Runnable screenShareTimeout = () -> {
        if (!screenShareStarting) return;
        screenShareStarting = false;
        screenSharing = false;
        setBroadcastField("screenShareStarting", false);
        setBroadcastField("screenSharing", false);
        setBroadcastField("lastError", "screen_permission_cancelled_or_timed_out");
        setBroadcastField("updatedAt", System.currentTimeMillis());
        refreshNotification();
    };

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            stopSelf();
            return START_NOT_STICKY;
        }

        String requestedRoom = intent.getStringExtra(EXTRA_ROOM_CODE);
        if (!TextUtils.isEmpty(requestedRoom)) {
            roomCode = requestedRoom;
            sessionRef = FirebaseDatabase.getInstance().getReference()
                    .child("sessions").child(roomCode);
        }

        String requestedToken = intent.getStringExtra(EXTRA_AGORA_TOKEN);
        if (!TextUtils.isEmpty(requestedToken)) agoraToken = requestedToken;

        String action = intent.getAction();
        if (ACTION_STOP_BROADCAST.equals(action)) {
            stopBroadcast();
            stopSelf();
            return START_NOT_STICKY;
        }

        if (TextUtils.isEmpty(roomCode)) {
            Log.e(TAG, "Cannot broadcast without a room code");
            stopSelf();
            return START_NOT_STICKY;
        }

        try {
            startAsMicrophoneForeground();
            ensureAgoraEngineAndChannel();

            if (ACTION_SET_MIC_MUTED.equals(action)) {
                setMicrophoneMuted(intent.getBooleanExtra(EXTRA_MUTED, false));
            } else if (ACTION_START_SCREEN_SHARE.equals(action)) {
                startScreenShare();
            } else if (ACTION_STOP_SCREEN_SHARE.equals(action)) {
                stopScreenShare();
            }
        } catch (Throwable error) {
            Log.e(TAG, "Teacher broadcast action failed", error);
            setBroadcastField("online", false);
            setBroadcastField("screenSharing", false);
            setBroadcastField("screenShareStarting", false);
            setBroadcastField("lastError", "broadcast_" + error.getClass().getSimpleName());
            stopSelf();
            return START_NOT_STICKY;
        }

        return START_NOT_STICKY;
    }

    private void ensureAgoraEngineAndChannel() {
        if (rtcEngine != null) return;

        try {
            RtcEngineConfig config = new RtcEngineConfig();
            config.mContext = getApplicationContext();
            config.mAppId = APP_ID;
            config.mEventHandler = new IRtcEngineEventHandler() {
                @Override
                public void onJoinChannelSuccess(String channel, int uid, int elapsed) {
                    Log.i(TAG, "Teacher joined classroom broadcast: " + channel + " uid=" + uid);
                    if (sessionRef != null) {
                        sessionRef.child("teacherAgoraUid").setValue(uid);
                        setBroadcastField("online", true);
                        setBroadcastField("lastError", null);
                        setBroadcastField("micMuted", microphoneMuted);
                        setBroadcastField("screenSharing", screenSharing);
                        setBroadcastField("updatedAt", System.currentTimeMillis());
                    }
                }

                @Override
                public void onError(int err) {
                    Log.e(TAG, "Agora error: " + err);
                    setBroadcastField("lastError", String.valueOf(err));
                }

                @Override
                public void onLocalVideoStateChanged(Constants.VideoSourceType source,
                                                     int state, int error) {
                    if (source != Constants.VideoSourceType.VIDEO_SOURCE_SCREEN_PRIMARY) return;
                    if (state == Constants.LOCAL_VIDEO_STREAM_STATE_FAILED) {
                        mainHandler.removeCallbacks(screenShareTimeout);
                        screenShareStarting = false;
                        screenSharing = false;
                        setBroadcastField("screenShareStarting", false);
                        setBroadcastField("screenSharing", false);
                        setBroadcastField("lastError", "screen_capture_" + error);
                        setBroadcastField("updatedAt", System.currentTimeMillis());
                        refreshNotification();
                    } else if (state == Constants.LOCAL_VIDEO_STREAM_STATE_CAPTURING
                            || state == Constants.LOCAL_VIDEO_STREAM_STATE_ENCODING) {
                        mainHandler.removeCallbacks(screenShareTimeout);
                        screenShareStarting = false;
                        screenSharing = true;
                        setBroadcastField("screenShareStarting", false);
                        setBroadcastField("lastError", null);
                        setBroadcastField("screenSharing", true);
                        setBroadcastField("updatedAt", System.currentTimeMillis());
                        refreshNotification();
                    }
                }
            };

            rtcEngine = RtcEngine.create(config);
            rtcEngine.enableAudio();
            rtcEngine.enableVideo();
            rtcEngine.setEnableSpeakerphone(true);

            ChannelMediaOptions options = new ChannelMediaOptions();
            options.clientRoleType = Constants.CLIENT_ROLE_BROADCASTER;
            options.publishMicrophoneTrack = true;
            options.publishCameraTrack = false;
            options.publishScreenCaptureVideo = false;
            options.publishScreenCaptureAudio = false;
            // The teacher must hear students who are allowed to speak in VR.
            options.autoSubscribeAudio = true;
            options.autoSubscribeVideo = false;

            int result = rtcEngine.joinChannel(agoraToken, roomCode, 0, options);
            if (result != 0) {
                Log.e(TAG, "Agora joinChannel failed: " + result);
                setBroadcastField("lastError", String.valueOf(result));
            }
        } catch (Throwable error) {
            Log.e(TAG, "Unable to start teacher classroom broadcast", error);
            rtcEngine = null;
            setBroadcastField("online", false);
            setBroadcastField("lastError", error.getClass().getSimpleName());
        }
    }

    private void setMicrophoneMuted(boolean muted) {
        microphoneMuted = muted;
        if (rtcEngine != null) rtcEngine.muteLocalAudioStream(muted);
        setBroadcastField("micMuted", muted);
        setBroadcastField("updatedAt", System.currentTimeMillis());
        refreshNotification();
    }

    private void startScreenShare() {
        if (rtcEngine == null || screenSharing || screenShareStarting) return;

        try {
            screenShareStarting = true;
            ScreenCaptureParameters parameters = new ScreenCaptureParameters();
            parameters.captureVideo = true;
            parameters.videoCaptureParameters = new ScreenCaptureParameters.VideoCaptureParameters();
            parameters.videoCaptureParameters.width = 1280;
            parameters.videoCaptureParameters.height = 720;
            parameters.videoCaptureParameters.framerate = 15;
            parameters.videoCaptureParameters.bitrate = 1200;
            // Keep classroom microphone audio live. Device playback capture is
            // not supported consistently across Android vendors and caused the
            // old screen-share path to terminate on some phones.
            parameters.captureAudio = false;
            int result = rtcEngine.startScreenCapture(parameters);
            if (result != 0) {
                screenShareStarting = false;
                Log.e(TAG, "startScreenCapture failed: " + result);
                setBroadcastField("screenShareStarting", false);
                setBroadcastField("lastError", String.valueOf(result));
                return;
            }

            ChannelMediaOptions options = new ChannelMediaOptions();
            options.publishMicrophoneTrack = true;
            options.publishCameraTrack = false;
            options.publishScreenCaptureVideo = true;
            options.publishScreenCaptureAudio = false;
            options.clientRoleType = Constants.CLIENT_ROLE_BROADCASTER;
            options.autoSubscribeAudio = true;
            int publishResult = rtcEngine.updateChannelMediaOptions(options);
            if (publishResult != 0) {
                Log.e(TAG, "Publishing screen track failed: " + publishResult);
                rtcEngine.stopScreenCapture();
                screenShareStarting = false;
                setBroadcastField("screenShareStarting", false);
                setBroadcastField("lastError", "publish_screen_" + publishResult);
                setBroadcastField("updatedAt", System.currentTimeMillis());
                return;
            }

            // Agora's full-screen-sharing extension owns MediaProjection and
            // its required foreground service. This service remains the
            // microphone foreground service; promoting it to mediaProjection
            // without the projection grant crashes on Android 14.
            setBroadcastField("screenShareStarting", true);
            setBroadcastField("screenSharing", false);
            setBroadcastField("lastError", null);
            setBroadcastField("updatedAt", System.currentTimeMillis());
            refreshNotification();
            mainHandler.removeCallbacks(screenShareTimeout);
            mainHandler.postDelayed(screenShareTimeout, 20000L);
        } catch (Throwable error) {
            mainHandler.removeCallbacks(screenShareTimeout);
            screenShareStarting = false;
            screenSharing = false;
            Log.e(TAG, "Unable to start screen sharing", error);
            setBroadcastField("screenShareStarting", false);
            setBroadcastField("lastError", error.getClass().getSimpleName());
            setBroadcastField("screenSharing", false);
        }
    }

    private void stopScreenShare() {
        mainHandler.removeCallbacks(screenShareTimeout);
        try {
            if (rtcEngine != null && (screenSharing || screenShareStarting)) {
                rtcEngine.stopScreenCapture();
                ChannelMediaOptions options = new ChannelMediaOptions();
                options.publishMicrophoneTrack = true;
                options.publishScreenCaptureVideo = false;
                options.publishScreenCaptureAudio = false;
                options.clientRoleType = Constants.CLIENT_ROLE_BROADCASTER;
                options.autoSubscribeAudio = true;
                rtcEngine.updateChannelMediaOptions(options);
            }
        } catch (Throwable error) {
            Log.w(TAG, "Unable to stop screen capture cleanly", error);
        }
        screenShareStarting = false;
        screenSharing = false;
        setBroadcastField("screenShareStarting", false);
        setBroadcastField("screenSharing", false);
        setBroadcastField("updatedAt", System.currentTimeMillis());
        refreshNotification();
    }

    private void stopBroadcast() {
        if (broadcastStopped) return;
        broadcastStopped = true;
        mainHandler.removeCallbacks(screenShareTimeout);
        RtcEngine engine = rtcEngine;
        rtcEngine = null;
        if (engine != null) {
            try {
                if (screenSharing || screenShareStarting) engine.stopScreenCapture();
                engine.leaveChannel();
                RtcEngine.destroy();
            } catch (Throwable error) {
                Log.w(TAG, "Unable to stop Agora cleanly", error);
            }
        }
        screenShareStarting = false;
        screenSharing = false;
        // The activity closes the session in one Firebase transaction. Do not
        // write broadcast state again during service destruction; that second
        // write used to race the close and show a misleading permission error.
    }

    private void setBroadcastField(String field, Object value) {
        if (sessionRef != null) sessionRef.child("broadcast").child(field).setValue(value);
    }

    private Notification buildNotification() {
        Intent stopIntent = new Intent(this, ScreenShareService.class)
                .setAction(ACTION_STOP_BROADCAST)
                .putExtra(EXTRA_ROOM_CODE, roomCode);
        int pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) pendingFlags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent stopPendingIntent = PendingIntent.getService(this, 0, stopIntent, pendingFlags);

        String state = screenSharing
                ? "Microphone and screen are live for VR students"
                : (microphoneMuted ? "Class microphone is muted" : "Class microphone is live for VR students");
        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("VR Classroom Teacher Console")
                .setContentText(state)
                .setSmallIcon(R.drawable.ic_screen_share)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .addAction(0, "Stop", stopPendingIntent)
                .build();
    }

    private void refreshNotification() {
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) manager.notify(NOTIFICATION_ID, buildNotification());
    }

    private void startAsMicrophoneForeground() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                    NOTIFICATION_ID,
                    buildNotification(),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
        } else {
            startForeground(NOTIFICATION_ID, buildNotification());
        }
    }

    @Override
    public void onDestroy() {
        stopBroadcast();
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "Teacher classroom broadcast", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Keeps teacher audio and screen sharing connected to VR students");
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }
}
