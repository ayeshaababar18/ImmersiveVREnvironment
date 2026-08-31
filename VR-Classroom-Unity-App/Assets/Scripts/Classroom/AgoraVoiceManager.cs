// =============================================================================
// AgoraVoiceManager.cs — Live Voice Audio via Agora RTC Engine
// =============================================================================
// Singleton MonoBehaviour that manages the Agora voice channel lifecycle.
//
// Responsibilities:
//   • Initialize Agora RtcEngine with our App ID + education audio profile
//   • Join the voice channel identified by the Firebase room code
//   • Expose SetMuted(bool) for FirebaseAudioMuteSync to call
//   • Log remote user join/leave events for debugging
//   • Gracefully leave and destroy the engine on app exit
//
// Dependencies (must be imported via Unity Asset Store or .unitypackage):
//   • Agora Voice SDK for Unity v4.x
//     Download: https://github.com/AgoraIO/agora-unity-rtc-sdk/releases
//     Import:   Assets → Import Package → Custom Package → agora_unity_rtc_sdk.unitypackage
//
// Usage in Scene:
//   1. Create an empty GameObject named "AgoraVoiceManager"
//   2. Attach this script to it
//   3. It will auto-initialise when the scene loads
//
// Channel naming convention:
//   The Agora channel name = Firebase room code (e.g. "483920").
//   This ensures everyone in the same Firebase session is in the same
//   Agora audio channel without extra coordination.
// =============================================================================

using System;
using System.Collections;
using System.Collections.Generic;
using Agora.Rtc;
using Firebase.Database;
using ImmersiveVREnvironment.Config;
using UnityEngine;
using UnityEngine.Networking;
using Google.MiniJSON;

namespace ImmersiveVREnvironment.Classroom
{
    public class AgoraVoiceManager : MonoBehaviour
    {
        // ─── Singleton ──────────────────────────────────────────────────────
        public static AgoraVoiceManager Instance { get; private set; }

        // ─── Public Events (subscribe to detect active speakers) ─────────────
        /// <summary>Fired on main thread. uid = Agora UID, isSpeaking = true/false.</summary>
        public static event Action<uint, bool> OnActiveSpeakerChanged;

        // ─── Private State ──────────────────────────────────────────────────
        private IRtcEngine _rtcEngine;
        private bool _isInChannel;
        private bool _isMuted;
        private string _currentChannelName;
        private uint _localAgoraUid;
        // Maps Agora UID → Firebase UID (populated when remote users join)
        private readonly Dictionary<uint, string> _agoraToFirebaseUid = new Dictionary<uint, string>();

        // ─── Lifecycle ───────────────────────────────────────────────────────

        private void Awake()
        {
            if (Instance != null && Instance != this)
            {
                Destroy(gameObject);
                return;
            }

            Instance = this;
            DontDestroyOnLoad(gameObject);
        }

        private void Start()
        {
            FirebaseUnityBootstrap.RunWhenReady(StartAuthenticatedSession);
        }

        private void StartAuthenticatedSession()
        {
            // Read the room code that was passed from the Android app via Intent
            AndroidIntentReceiver.ReadIntent();
            string roomCode = AndroidIntentReceiver.SharedRoomCode;

            if (string.IsNullOrEmpty(roomCode))
            {
                Debug.LogWarning("[Agora] No room code found — voice channel will not be joined.");
                return;
            }

            if (string.IsNullOrEmpty(AgoraConfig.AppId) || AgoraConfig.AppId == "YOUR_AGORA_APP_ID")
            {
                Debug.LogError("[Agora] App ID is not set! Open AgoraConfig.cs and paste your App ID from console.agora.io.");
                return;
            }

            if (Application.platform == RuntimePlatform.Android &&
                !UnityEngine.Android.Permission.HasUserAuthorizedPermission(
                    UnityEngine.Android.Permission.Microphone))
            {
                UnityEngine.Android.Permission.RequestUserPermission(
                    UnityEngine.Android.Permission.Microphone);
                StartCoroutine(JoinAfterMicrophonePermission(roomCode));
                return;
            }

            InitializeAgora();
            StartCoroutine(JoinWithSecureToken(roomCode, true));
        }

        private IEnumerator JoinWithSecureToken(string roomCode, bool publishMicrophone)
        {
            string firebaseToken = AndroidIntentReceiver.SharedFirebaseIdToken;
            if (string.IsNullOrEmpty(firebaseToken))
            {
                Debug.LogError("[Agora] Firebase authentication token is missing; refusing unauthenticated Agora join.");
                yield break;
            }

            string endpoint = AgoraConfig.TokenServerUrl;
            var payload = new Dictionary<string, object> { { "data", new Dictionary<string, object> {
                { "roomCode", roomCode }, { "uid", 0 }, { "role", "publisher" }
            } } };
            using (var request = new UnityWebRequest(endpoint, "POST"))
            {
                request.uploadHandler = new UploadHandlerRaw(System.Text.Encoding.UTF8.GetBytes(Json.Serialize(payload)));
                request.downloadHandler = new DownloadHandlerBuffer();
                request.SetRequestHeader("Content-Type", "application/json");
                request.SetRequestHeader("Authorization", "Bearer " + firebaseToken);
                yield return request.SendWebRequest();
                if (request.result != UnityWebRequest.Result.Success)
                {
                    Debug.LogError("[Agora] Secure token request failed: " + request.error);
                    yield break;
                }

                var envelope = Json.Deserialize(request.downloadHandler.text) as IDictionary;
                var result = envelope?["result"] as IDictionary ?? envelope?["data"] as IDictionary;
                string token = result?["token"] as string;
                if (string.IsNullOrEmpty(token))
                {
                    Debug.LogError("[Agora] Token service returned no token.");
                    yield break;
                }
                JoinVoiceChannel(roomCode, publishMicrophone, token);
            }
        }
        private System.Collections.IEnumerator JoinAfterMicrophonePermission(string roomCode)
        {
            yield return new WaitForSeconds(0.5f);
            if (!UnityEngine.Android.Permission.HasUserAuthorizedPermission(
                    UnityEngine.Android.Permission.Microphone))
            {
                Debug.LogWarning("[Agora] Microphone permission was denied; joining listen-only mode.");
                InitializeAgora();
                StartCoroutine(JoinWithSecureToken(roomCode, false));
                yield break;
            }
            InitializeAgora();
            StartCoroutine(JoinWithSecureToken(roomCode, true));
        }

        private void OnDestroy()
        {
            LeaveAndDestroy();
        }

        private void OnApplicationQuit()
        {
            LeaveAndDestroy();
        }

        // ─── Agora Initialisation ────────────────────────────────────────────

        private void InitializeAgora()
        {
            // Create the RtcEngine instance with our App ID
            _rtcEngine = Agora.Rtc.RtcEngine.CreateAgoraRtcEngine();

            var context = new RtcEngineContext
            {
                appId = AgoraConfig.AppId,
                // AUDIO_SCENARIO_GAME_STREAMING: best for real-time voice in shared spaces.
                audioScenario = AUDIO_SCENARIO_TYPE.AUDIO_SCENARIO_GAME_STREAMING,
                channelProfile = CHANNEL_PROFILE_TYPE.CHANNEL_PROFILE_LIVE_BROADCASTING,
            };

            var result = _rtcEngine.Initialize(context);
            if (result != 0)
            {
                Debug.LogError($"[Agora] RtcEngine.Initialize failed with code: {result}");
                return;
            }

            // Enable audio and video (for screen sharing from Teacher)
            _rtcEngine.EnableAudio();
            _rtcEngine.EnableVideo();

            // Enable volume indication: report every 200ms, smooth over 3 samples
            // This powers the Speaker Identification feature (E4-US5)
            _rtcEngine.EnableAudioVolumeIndication(200, 3, true);

            // Register event handler for join/leave/error callbacks
            _rtcEngine.InitEventHandler(new AgoraEventHandler(this));

            Debug.Log("[Agora] RtcEngine initialized successfully.");
        }

        // ─── Channel Join / Leave ────────────────────────────────────────────

        private void JoinVoiceChannel(string channelName, bool publishMicrophone = true, string token = null)
        {
            if (_rtcEngine == null)
            {
                Debug.LogError("[Agora] Cannot join channel — RtcEngine is null.");
                return;
            }

            _currentChannelName = channelName;
            bool isTeacher = AndroidIntentReceiver.SharedIsTeacher;

            // Configure channel media options:
            //   Teacher   → BROADCASTER: publishes microphone, receives all
            //   Student   → AUDIENCE:    publishes microphone, receives all
            // Both roles publish their mic (students can speak when unmuted).
            var options = new ChannelMediaOptions();
            options.publishMicrophoneTrack.SetValue(publishMicrophone);   // publish mic by default
            options.autoSubscribeAudio.SetValue(true);        // receive all voices
            options.clientRoleType.SetValue(
                isTeacher
                    ? CLIENT_ROLE_TYPE.CLIENT_ROLE_BROADCASTER
                    : CLIENT_ROLE_TYPE.CLIENT_ROLE_BROADCASTER // students also broadcast (teacher can mute)
            );
            options.channelProfile.SetValue(CHANNEL_PROFILE_TYPE.CHANNEL_PROFILE_LIVE_BROADCASTING);

            // uid = 0 lets Agora auto-assign a unique ID
            int joinResult = _rtcEngine.JoinChannel(token ?? AgoraConfig.Token, channelName, 0, options);

            if (joinResult != 0)
            {
                Debug.LogError($"[Agora] JoinChannel failed with code: {joinResult}");
            }
            else
            {
                Debug.Log($"[Agora] Joining channel: '{channelName}' as {(isTeacher ? "Teacher/Host" : "Student")} (mic publish={publishMicrophone})");
            }
        }

        private void LeaveAndDestroy()
        {
            if (_rtcEngine == null) return;

            if (_isInChannel)
            {
                _rtcEngine.LeaveChannel();
                _isInChannel = false;
                Debug.Log("[Agora] Left voice channel.");
            }

            _rtcEngine.Dispose();
            _rtcEngine = null;
            Debug.Log("[Agora] RtcEngine destroyed.");
        }

        // ─── Public API ───────────────────────────────────────────────────────

        /// <summary>
        /// Mutes or unmutes the local microphone in the Agora channel.
        /// Called by FirebaseAudioMuteSync when Firebase flags change.
        /// </summary>
        public void SetMuted(bool muted)
        {
            if (_rtcEngine == null || !_isInChannel)
            {
                // Cache mute state — apply when we join later
                _isMuted = muted;
                return;
            }

            _isMuted = muted;
            _rtcEngine.MuteLocalAudioStream(muted);
            Debug.Log($"[Agora] Local microphone {(muted ? "MUTED" : "UNMUTED")} via Firebase signal.");
        }

        /// <summary>
        /// Returns whether the local mic is currently muted.
        /// </summary>
        public bool IsMuted => _isMuted;

        // ─── Called by AgoraEventHandler ─────────────────────────────────────

        internal void OnJoinChannelSuccess(string channel, uint uid)
        {
            _isInChannel = true;
            _localAgoraUid = uid;
            Debug.Log($"[Agora] ✅ Joined channel '{channel}' as UID {uid}");

            // Apply any pending mute state that was set before we joined
            if (_isMuted)
                _rtcEngine.MuteLocalAudioStream(true);

            // Write our Agora UID to Firebase so SpeakerIndicator can map UID → Firebase UID
            string firebaseUid = AndroidIntentReceiver.SharedUserId;
            if (!string.IsNullOrEmpty(_currentChannelName) && !string.IsNullOrEmpty(firebaseUid))
            {
                string path = $"sessions/{_currentChannelName}/participants/{firebaseUid}/agoraUid";
                if (FirebaseRestDatabase.Instance != null) FirebaseRestDatabase.Instance.Put(path, (long)uid);
                else FirebaseDatabase.DefaultInstance.GetReference(path).SetValueAsync((long)uid);
            }
        }

        internal void OnActiveSpeaker(uint[] speakingUids, float[] volumes)
        {
            // Fire event for each speaker status change
            foreach (uint uid in speakingUids)
            {
                OnActiveSpeakerChanged?.Invoke(uid, true);
            }
        }

        internal void OnLeaveChannel()
        {
            _isInChannel = false;
            Debug.Log("[Agora] Left channel.");
        }

        internal void OnError(int error, string msg)
        {
            Debug.LogError($"[Agora] Error {error}: {msg}");
        }

        internal void OnRemoteUserJoined(uint uid)
        {
            Debug.Log($"[Agora] Remote user joined: UID={uid}");
            // Fire an event if someone needs to know a user joined (like the projector)
            OnRemoteUserJoinedEvent?.Invoke(uid);
        }

        public static event Action<uint> OnRemoteUserJoinedEvent;
        public static event Action<uint> OnRemoteUserLeftEvent;

        internal void OnRemoteUserLeft(uint uid, USER_OFFLINE_REASON_TYPE reason)
        {
            Debug.Log($"[Agora] Remote user left: UID={uid}, Reason={reason}");
            OnRemoteUserLeftEvent?.Invoke(uid);
        }

        // ─── Event Handler Inner Class ────────────────────────────────────────

        private class AgoraEventHandler : IRtcEngineEventHandler
        {
            private readonly AgoraVoiceManager _manager;

            public AgoraEventHandler(AgoraVoiceManager manager)
            {
                _manager = manager;
            }

            public override void OnJoinChannelSuccess(RtcConnection connection, int elapsed)
            {
                // Marshal back to main thread (Unity API calls must be on main thread)
                UnityMainThreadDispatcher.Instance().Enqueue(() =>
                    _manager.OnJoinChannelSuccess(connection.channelId, connection.localUid));
            }

            public override void OnLeaveChannel(RtcConnection connection, RtcStats stats)
            {
                UnityMainThreadDispatcher.Instance().Enqueue(() => _manager.OnLeaveChannel());
            }

            public override void OnError(int error, string msg)
            {
                UnityMainThreadDispatcher.Instance().Enqueue(() => _manager.OnError(error, msg));
            }

            public override void OnUserJoined(RtcConnection connection, uint remoteUid, int elapsed)
            {
                UnityMainThreadDispatcher.Instance().Enqueue(() => _manager.OnRemoteUserJoined(remoteUid));
            }

            public override void OnUserOffline(RtcConnection connection, uint remoteUid, USER_OFFLINE_REASON_TYPE reason)
            {
                UnityMainThreadDispatcher.Instance().Enqueue(() => _manager.OnRemoteUserLeft(remoteUid, reason));
            }

            public override void OnAudioVolumeIndication(RtcConnection connection,
                AudioVolumeInfo[] speakers, uint speakerNumber, int totalVolume)
            {
                if (speakers == null || speakerNumber == 0) return;

                // Collect UIDs that are currently speaking (volume > threshold)
                const int SpeakingThreshold = 30;
                var activeUids = new List<uint>();
                foreach (var speaker in speakers)
                {
                    if (speaker.volume > SpeakingThreshold && speaker.uid != 0)
                        activeUids.Add(speaker.uid);
                }

                // Fire on main thread
                var snapshot = activeUids.ToArray();
                UnityMainThreadDispatcher.Instance().Enqueue(() =>
                {
                    foreach (uint uid in snapshot)
                        OnActiveSpeakerChanged?.Invoke(uid, true);
                });
            }
        }
    }
}
