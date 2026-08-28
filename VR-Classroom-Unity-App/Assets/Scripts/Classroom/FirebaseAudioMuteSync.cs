using Firebase.Database;
using UnityEngine;

namespace ImmersiveVREnvironment.Classroom
{
    public sealed class FirebaseAudioMuteSync : MonoBehaviour
    {
        private static bool _created;
        private DatabaseReference _sessionRef;
        private DatabaseReference _participantMuteRef;
        private Coroutine _globalWatch;
        private Coroutine _participantWatch;
        private bool _globalMuted;
        private bool _participantMuted;

        [RuntimeInitializeOnLoadMethod(RuntimeInitializeLoadType.AfterSceneLoad)]
        private static void Create()
        {
            if (_created)
            {
                return;
            }

            _created = true;
            DontDestroyOnLoad(new GameObject(nameof(FirebaseAudioMuteSync)).AddComponent<FirebaseAudioMuteSync>().gameObject);
        }

        private void Start()
        {
            FirebaseUnityBootstrap.RunWhenReady(InitializeFirebaseListeners);
        }

        private void InitializeFirebaseListeners()
        {
            AndroidIntentReceiver.ReadIntent();

            if (string.IsNullOrEmpty(AndroidIntentReceiver.SharedRoomCode))
            {
                Debug.Log("[AudioMuteSync] No room code found; microphone sync disabled.");
                return;
            }

            if (FirebaseRestDatabase.Instance != null)
            {
                string room = AndroidIntentReceiver.SharedRoomCode;
                _globalWatch = FirebaseRestDatabase.Instance.Watch(
                        $"sessions/{room}/isMuted", 0.75f,
                        value => { _globalMuted = value is bool b && b; ApplyMuteState(); });
                if (!string.IsNullOrEmpty(AndroidIntentReceiver.SharedUserId))
                {
                    _participantWatch = FirebaseRestDatabase.Instance.Watch(
                            $"sessions/{room}/participants/{AndroidIntentReceiver.SharedUserId}/isMuted",
                            0.75f,
                            value => { _participantMuted = value is bool b && b; ApplyMuteState(); });
                }
                return;
            }

            _sessionRef = FirebaseDatabase.DefaultInstance
                .GetReference("sessions")
                .Child(AndroidIntentReceiver.SharedRoomCode);
            _sessionRef.Child("isMuted").ValueChanged += OnGlobalMuteChanged;

            if (!string.IsNullOrEmpty(AndroidIntentReceiver.SharedUserId))
            {
                _participantMuteRef = _sessionRef
                    .Child("participants")
                    .Child(AndroidIntentReceiver.SharedUserId)
                    .Child("isMuted");
                _participantMuteRef.ValueChanged += OnParticipantMuteChanged;
            }
        }

        private void OnDestroy()
        {
            if (FirebaseRestDatabase.Instance != null)
            {
                FirebaseRestDatabase.Instance.StopWatch(_globalWatch);
                FirebaseRestDatabase.Instance.StopWatch(_participantWatch);
            }
            if (_sessionRef != null)
            {
                _sessionRef.Child("isMuted").ValueChanged -= OnGlobalMuteChanged;
            }

            if (_participantMuteRef != null)
            {
                _participantMuteRef.ValueChanged -= OnParticipantMuteChanged;
            }
        }

        private void OnGlobalMuteChanged(object sender, ValueChangedEventArgs args)
        {
            _globalMuted = args.Snapshot.Exists && args.Snapshot.Value is bool value && value;
            ApplyMuteState();
        }

        private void OnParticipantMuteChanged(object sender, ValueChangedEventArgs args)
        {
            _participantMuted = args.Snapshot.Exists && args.Snapshot.Value is bool value && value;
            ApplyMuteState();
        }

        private void ApplyMuteState()
        {
            var shouldMute = !AndroidIntentReceiver.SharedIsTeacher && (_globalMuted || _participantMuted);

            // Route the mute signal to the Agora voice engine.
            // AgoraVoiceManager.SetMuted() calls RtcEngine.MuteLocalAudioStream(bool)
            // which stops/resumes microphone publishing in the Agora channel.
            AgoraVoiceManager.Instance?.SetMuted(shouldMute);

            Debug.Log($"[AudioMuteSync] Microphone muted: {shouldMute} " +
                      $"(globalMuted={_globalMuted}, participantMuted={_participantMuted}, isTeacher={AndroidIntentReceiver.SharedIsTeacher})");
        }
    }
}
