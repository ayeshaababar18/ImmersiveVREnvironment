package com.vrclassroom.app;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Build;
import android.util.Log;
import android.webkit.PermissionRequest;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;
import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.List;

/**
 * Shared communication audio routing (Android 7–14+) and WebView permission filtering
 * for {@link StudentSessionActivity} and {@link TeacherSessionActivity}.
 */
public final class SessionAudioHelper {

    private static final String TAG = "SessionAudioHelper";

    private SessionAudioHelper() {}

    /**
     * Configures {@link AudioManager} for live WebRTC classroom communication.
     * On Android 12+ (API 31+), prefers any connected wired/USB/Bluetooth headset and
     * otherwise selects {@link AudioDeviceInfo#TYPE_BUILTIN_SPEAKER} via
     * {@code setCommunicationDevice} instead of the deprecated {@code setSpeakerphoneOn}.
     */
    public static void enableCommunicationAudio(@NonNull Context context) {
        AudioManager audioManager = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (audioManager == null) return;

        audioManager.setMode(AudioManager.MODE_IN_COMMUNICATION);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (!applyCommunicationDeviceApi31(audioManager)) {
                // Fallback if vendor ROM did not expose a usable communication device
                try {
                    audioManager.setSpeakerphoneOn(true);
                } catch (RuntimeException ignored) {}
            }
        } else {
            boolean hasHeadset = false;
            try {
                hasHeadset = audioManager.isWiredHeadsetOn() || audioManager.isBluetoothA2dpOn();
            } catch (RuntimeException ignored) {}
            audioManager.setSpeakerphoneOn(!hasHeadset);
        }
    }

    /** Restores default device audio routing when leaving a live session. */
    public static void restoreNormalAudio(@NonNull Context context) {
        AudioManager audioManager = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (audioManager == null) return;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                audioManager.clearCommunicationDevice();
            } catch (RuntimeException e) {
                Log.w(TAG, "clearCommunicationDevice failed: " + e.getMessage());
            }
        }
        try {
            audioManager.setSpeakerphoneOn(false);
            audioManager.setMode(AudioManager.MODE_NORMAL);
        } catch (RuntimeException ignored) {}
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private static boolean applyCommunicationDeviceApi31(@NonNull AudioManager audioManager) {
        try {
            List<AudioDeviceInfo> devices = audioManager.getAvailableCommunicationDevices();
            AudioDeviceInfo preferred = selectPreferredCommunicationDevice(devices);
            if (preferred != null) {
                return audioManager.setCommunicationDevice(preferred);
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "setCommunicationDevice failed: " + e.getMessage());
        }
        return false;
    }

    /**
     * Picks a connected headset (wired, USB, BLE, or BT SCO) when present, otherwise
     * the built-in speakerphone so WebRTC audio never gets stuck on the quiet earpiece.
     */
    @RequiresApi(Build.VERSION_CODES.S)
    @Nullable
    static AudioDeviceInfo selectPreferredCommunicationDevice(@Nullable List<AudioDeviceInfo> devices) {
        if (devices == null || devices.isEmpty()) return null;
        int[] types = new int[devices.size()];
        for (int i = 0; i < devices.size(); i++) {
            types[i] = devices.get(i).getType();
        }
        int bestIdx = selectPreferredDeviceIndex(types);
        return bestIdx >= 0 ? devices.get(bestIdx) : null;
    }

    /**
     * Pure index-selection helper for {@link #selectPreferredCommunicationDevice(List)},
     * testable on the JVM without Android framework {@link AudioDeviceInfo} mocks.
     */
    static int selectPreferredDeviceIndex(@Nullable int[] deviceTypes) {
        if (deviceTypes == null || deviceTypes.length == 0) return -1;
        int speakerIdx = -1;
        int btIdx = -1;
        for (int i = 0; i < deviceTypes.length; i++) {
            int t = deviceTypes[i];
            if (t == AudioDeviceInfo.TYPE_WIRED_HEADSET
                    || t == AudioDeviceInfo.TYPE_WIRED_HEADPHONES
                    || t == AudioDeviceInfo.TYPE_USB_HEADSET) {
                return i;
            }
            if ((t == AudioDeviceInfo.TYPE_BLE_HEADSET
                    || t == AudioDeviceInfo.TYPE_BLUETOOTH_SCO) && btIdx == -1) {
                btIdx = i;
            }
            if (t == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER && speakerIdx == -1) {
                speakerIdx = i;
            }
        }
        return btIdx != -1 ? btIdx : speakerIdx;
    }

    /**
     * Filters WebView {@link PermissionRequest} resources against the OS runtime permissions
     * currently held by the app so denied microphone/camera permissions are never falsely
     * granted inside WebRTC.
     */
    @NonNull
    public static String[] filterGrantedWebResources(@NonNull Context context,
                                                     @Nullable String[] requestedResources) {
        boolean hasAudio = ContextCompat.checkSelfPermission(
                context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        boolean hasCamera = ContextCompat.checkSelfPermission(
                context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
        return filterGrantedWebResources(hasAudio, hasCamera, requestedResources);
    }

    @NonNull
    static String[] filterGrantedWebResources(boolean hasAudioPermission,
                                              boolean hasCameraPermission,
                                              @Nullable String[] requestedResources) {
        String[] candidates = (requestedResources == null || requestedResources.length == 0)
                ? new String[]{
                        PermissionRequest.RESOURCE_AUDIO_CAPTURE,
                        PermissionRequest.RESOURCE_VIDEO_CAPTURE}
                : requestedResources;

        List<String> granted = new ArrayList<>();
        for (String res : candidates) {
            if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(res)) {
                if (hasAudioPermission) granted.add(res);
            } else if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(res)) {
                if (hasCameraPermission) granted.add(res);
            } else if (res != null) {
                granted.add(res);
            }
        }
        return granted.toArray(new String[0]);
    }

    public static boolean hasRecordAudioPermission(@NonNull Context context) {
        return ContextCompat.checkSelfPermission(
                context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }
}
