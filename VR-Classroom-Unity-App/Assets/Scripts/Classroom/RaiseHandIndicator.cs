// =============================================================================
// RaiseHandIndicator.cs — VR Floating Hand Icon Above Avatar
// =============================================================================
// Attach this to each networked player avatar in the scene.
// It listens to Firebase for raisedHand changes and shows/hides a floating
// "raised hand" UI element above that avatar's head.
//
// Setup in Unity Editor:
//   1. On each player avatar prefab, attach this script.
//   2. Create a child GameObject named "HandRaisedIcon" (a Canvas in World Space,
//      or a simple 3D TextMesh/Sprite).
//   3. Drag that icon into the "handIcon" field in the Inspector.
//   4. The script reads the Firebase userId from the parent or a NetworkPlayer script.
// =============================================================================

using Firebase.Database;
using UnityEngine;

namespace ImmersiveVREnvironment.Classroom
{
    public class RaiseHandIndicator : MonoBehaviour
    {
        [Header("References")]
        [Tooltip("The floating hand icon GameObject to show/hide above the avatar.")]
        public GameObject handIcon;

        [Tooltip("Vertical offset above the avatar head (in world units).")]
        public float heightOffset = 0.4f;

        [Header("Data")]
        [Tooltip("Firebase UID for this player. Set this from the NetworkPlayer component.")]
        public string playerId;

        private DatabaseReference _handRef;
        private bool _isRaised;
        private Coroutine _handWatch;

        private void Start()
        {
            FirebaseUnityBootstrap.RunWhenReady(InitializeFirebaseListener);
        }

        private void InitializeFirebaseListener()
        {
            AndroidIntentReceiver.ReadIntent();
            string roomCode = AndroidIntentReceiver.SharedRoomCode;

            if (string.IsNullOrEmpty(roomCode) || string.IsNullOrEmpty(playerId))
            {
                Debug.LogWarning("[RaiseHandIndicator] Room code or player ID not set — hand indicator disabled.");
                if (handIcon != null) handIcon.SetActive(false);
                enabled = false;
                return;
            }

            if (FirebaseRestDatabase.Instance != null)
            {
                _handWatch = FirebaseRestDatabase.Instance.Watch($"sessions/{roomCode}/participants/{playerId}/raisedHand", 0.75f, value => ApplyHandState(value is bool b && b));
                if (handIcon != null) handIcon.SetActive(false);
                return;
            }
            _handRef = FirebaseDatabase.DefaultInstance
                .GetReference("sessions")
                .Child(roomCode)
                .Child("participants")
                .Child(playerId)
                .Child("raisedHand");

            _handRef.ValueChanged += OnHandChanged;

            if (handIcon != null) handIcon.SetActive(false);
        }

        private void OnDestroy()
        {
            if (FirebaseRestDatabase.Instance != null) FirebaseRestDatabase.Instance.StopWatch(_handWatch);
            if (_handRef != null)
                _handRef.ValueChanged -= OnHandChanged;
        }

        private void LateUpdate()
        {
            // Keep icon above the avatar's head and always facing camera
            if (handIcon != null && handIcon.activeSelf)
            {
                handIcon.transform.position = transform.position + Vector3.up * heightOffset;

                // Billboard: face the main camera
                Camera cam = Camera.main;
                if (cam != null)
                {
                    handIcon.transform.LookAt(handIcon.transform.position + cam.transform.forward);
                }
            }
        }

        private void OnHandChanged(object sender, ValueChangedEventArgs args)
        {
            if (args.DatabaseError == null) ApplyHandState(args.Snapshot != null && args.Snapshot.Exists && args.Snapshot.Value is bool b && b);
        }

        private void ApplyHandState(bool raised)
        {
            if (raised == _isRaised) return;
            _isRaised = raised;
            if (handIcon != null) handIcon.SetActive(_isRaised);
            Debug.Log($"[RaiseHandIndicator] Player {playerId} hand raised: {_isRaised}");
        }

        /// <summary>
        /// Call this from the NetworkPlayer component after it receives the Firebase userId.
        /// </summary>
        public void Initialize(string userId)
        {
            if (handIcon != null && handIcon.name == "SpeakerGlow")
            {
                var handClone = Instantiate(handIcon, handIcon.transform.parent);
                handClone.name = "HandRaisedIcon";
                handIcon = handClone;
            }
            playerId = userId;
            // Restart listener with the new ID
            if (isActiveAndEnabled)
            {
                OnDestroy();
                FirebaseUnityBootstrap.RunWhenReady(InitializeFirebaseListener);
            }
        }
    }
}
