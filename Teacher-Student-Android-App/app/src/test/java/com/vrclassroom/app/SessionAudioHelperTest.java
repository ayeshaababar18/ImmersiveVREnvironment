package com.vrclassroom.app;

import android.media.AudioDeviceInfo;
import android.webkit.PermissionRequest;

import org.junit.Test;

import static org.junit.Assert.*;

/**
 * Unit tests for {@link SessionAudioHelper}: Android 12+ communication device selection
 * and WebView permission filtering against OS-level grants.
 */
public class SessionAudioHelperTest {

    @Test
    public void selectPreferredDeviceIndex_prefersWiredOrUsbHeadsetOverSpeaker() {
        int[] types = {
                AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
                AudioDeviceInfo.TYPE_WIRED_HEADSET
        };
        assertEquals(2, SessionAudioHelper.selectPreferredDeviceIndex(types));
    }

    @Test
    public void selectPreferredDeviceIndex_prefersBluetoothOverSpeaker() {
        int[] types = {
                AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO
        };
        assertEquals(2, SessionAudioHelper.selectPreferredDeviceIndex(types));
    }

    @Test
    public void selectPreferredDeviceIndex_fallsBackToSpeakerWhenNoHeadsetConnected() {
        int[] types = {
                AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
        };
        assertEquals(1, SessionAudioHelper.selectPreferredDeviceIndex(types));
    }

    @Test
    public void selectPreferredDeviceIndex_returnsNegativeOneWhenEmpty() {
        assertEquals(-1, SessionAudioHelper.selectPreferredDeviceIndex(null));
        assertEquals(-1, SessionAudioHelper.selectPreferredDeviceIndex(new int[0]));
    }

    @Test
    public void filterGrantedWebResources_dropsDeniedMicAndKeepsAllowedResources() {
        String[] req = {
                PermissionRequest.RESOURCE_AUDIO_CAPTURE,
                PermissionRequest.RESOURCE_VIDEO_CAPTURE
        };
        assertArrayEquals(
                new String[]{PermissionRequest.RESOURCE_VIDEO_CAPTURE},
                SessionAudioHelper.filterGrantedWebResources(false, true, req));
        assertArrayEquals(
                new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE},
                SessionAudioHelper.filterGrantedWebResources(true, false, req));
        assertEquals(
                0,
                SessionAudioHelper.filterGrantedWebResources(false, false, req).length);
    }

    @Test
    public void filterGrantedWebResources_handlesNullRequestWithPermissionsHeld() {
        assertArrayEquals(
                new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE},
                SessionAudioHelper.filterGrantedWebResources(true, false, null));
    }
}
