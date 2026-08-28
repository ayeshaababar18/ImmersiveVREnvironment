// =============================================================================
// SpeakerIndicator.cs — E4-US5: Speaker Identification
// =============================================================================
// Listens to AgoraVoiceManager.OnActiveSpeakerChanged.
// When a user speaks, finds their avatar in the scene by matching Agora UID
// to Firebase UID (stored in sessions/{room}/participants/{uid}/agoraUid).
// Activates a glowing nameplate/ring above the active speaker's avatar.
//
// Setup:
//   Attach this to an empty GameObject in the VR scene.
//   On each player avatar prefab, add a child named "SpeakerGlow" (a glowing
//   sprite or particle). SpeakerIndicator will find them by that name.
// =============================================================================

using System.Collections;
using System.Collections.Generic;
using Firebase.Database;
using UnityEngine;

namespace ImmersiveVREnvironment.Classroom
{
    public sealed class SpeakerIndicator : MonoBehaviour
    {
        [Header("Glow Settings")]
        [Tooltip("Color to tint the speaker glow ring.")]
        public Color speakingColor = new Color(0.2f, 1f, 0.4f, 0.9f);

        [Tooltip("How many seconds after speaking stops before glow hides.")]
        public float silenceTimeout = 0.6f;

        // Agora UID -> Firebase UID mapping, loaded from Firebase
        private readonly Dictionary<long, string> _agoraToFirebase = new Dictionary<long, string>();
        // Firebase UID -> currently active SpeakerGlow object
        private readonly Dictionary<string, GameObject> _glowObjects = new Dictionary<string, GameObject>();
        // Firebase UID -> timer coroutine
        private readonly Dictionary<string, Coroutine> _silenceTimers = new Dictionary<string, Coroutine>();

        private DatabaseReference _participantsRef;
        private string _roomCode;
        private Coroutine _participantsWatch;

        private void Start()
        {
            FirebaseUnityBootstrap.RunWhenReady(InitializeFirebaseListeners);
        }

        private void InitializeFirebaseListeners()
        {
            AndroidIntentReceiver.ReadIntent();
            _roomCode = AndroidIntentReceiver.SharedRoomCode;

            if (string.IsNullOrEmpty(_roomCode))
            {
                Debug.LogWarning("[SpeakerIndicator] No room code — speaker ID disabled.");
                enabled = false;
                return;
            }

            if (FirebaseRestDatabase.Instance != null)
            {
                _participantsWatch = FirebaseRestDatabase.Instance.Watch($"sessions/{_roomCode}/participants", 0.75f, OnRestParticipantsChanged);
                AgoraVoiceManager.OnActiveSpeakerChanged += OnSpeakerChanged;
                return;
            }

            // Listen for all participants' agoraUid fields so we can build the mapping
            _participantsRef = FirebaseDatabase.DefaultInstance
                .GetReference("sessions")
                .Child(_roomCode)
                .Child("participants");

            _participantsRef.ValueChanged += OnParticipantsChanged;

            // Subscribe to Agora speaker events
            AgoraVoiceManager.OnActiveSpeakerChanged += OnSpeakerChanged;
        }

        private void OnDestroy()
        {
            if (FirebaseRestDatabase.Instance != null) FirebaseRestDatabase.Instance.StopWatch(_participantsWatch);
            if (_participantsRef != null)
                _participantsRef.ValueChanged -= OnParticipantsChanged;

            AgoraVoiceManager.OnActiveSpeakerChanged -= OnSpeakerChanged;
        }

        private void OnRestParticipantsChanged(object value)
        {
            _agoraToFirebase.Clear();
            var participants = value as IDictionary;
            if (participants != null)
                foreach (DictionaryEntry entry in participants)
                {
                    var participant = entry.Value as IDictionary;
                    if (participant != null && long.TryParse(participant["agoraUid"]?.ToString(), out long agoraUid))
                        _agoraToFirebase[agoraUid] = entry.Key.ToString();
                }
        }

        private void OnParticipantsChanged(object sender, ValueChangedEventArgs args)
        {
            if (args.Snapshot == null || !args.Snapshot.Exists) return;

            _agoraToFirebase.Clear();
            foreach (var child in args.Snapshot.Children)
            {
                string firebaseUid = child.Key;
                var agoraUidSnap = child.Child("agoraUid");
                if (agoraUidSnap.Exists && agoraUidSnap.Value is long agoraUid)
                {
                    _agoraToFirebase[agoraUid] = firebaseUid;
                }
            }
            Debug.Log($"[SpeakerIndicator] UID map updated: {_agoraToFirebase.Count} participants.");
        }

        private void OnSpeakerChanged(uint agoraUid, bool isSpeaking)
        {
            if (!_agoraToFirebase.TryGetValue((long)agoraUid, out string firebaseUid))
            {
                Debug.Log($"[SpeakerIndicator] Unknown Agora UID {agoraUid} — mapping not yet loaded.");
                return;
            }

            if (isSpeaking)
                ActivateGlow(firebaseUid);
            else
                ScheduleSilenceHide(firebaseUid);
        }

        private void ActivateGlow(string firebaseUid)
        {
            // Cancel any pending hide timer
            if (_silenceTimers.TryGetValue(firebaseUid, out Coroutine timer) && timer != null)
            {
                StopCoroutine(timer);
                _silenceTimers.Remove(firebaseUid);
            }

            // Find or cache the SpeakerGlow child on the matching avatar
            if (!_glowObjects.TryGetValue(firebaseUid, out GameObject glow) || glow == null)
            {
                // Find avatar with matching RaiseHandIndicator.playerId
                var indicators = FindObjectsOfType<RaiseHandIndicator>();
                foreach (var indicator in indicators)
                {
                    if (indicator.playerId == firebaseUid)
                    {
                        var glowChild = indicator.transform.Find("SpeakerGlow");
                        if (glowChild != null)
                        {
                            glow = glowChild.gameObject;
                            _glowObjects[firebaseUid] = glow;
                        }
                        break;
                    }
                }
            }

            if (glow != null)
            {
                glow.SetActive(true);
                var renderer = glow.GetComponent<Renderer>();
                if (renderer != null)
                    renderer.material.color = speakingColor;
            }

            if (_silenceTimers.TryGetValue(firebaseUid, out Coroutine existing) && existing != null) StopCoroutine(existing);
            _silenceTimers[firebaseUid] = StartCoroutine(HideAfterDelay(firebaseUid));
        }

        private void ScheduleSilenceHide(string firebaseUid)
        {
            if (_silenceTimers.ContainsKey(firebaseUid)) return;
            _silenceTimers[firebaseUid] = StartCoroutine(HideAfterDelay(firebaseUid));
        }

        private IEnumerator HideAfterDelay(string firebaseUid)
        {
            yield return new WaitForSeconds(silenceTimeout);
            if (_glowObjects.TryGetValue(firebaseUid, out GameObject glow) && glow != null)
                glow.SetActive(false);
            _silenceTimers.Remove(firebaseUid);
        }
    }
}
