using Fusion;
using ImmersiveVREnvironment.Network;
using UnityEngine;

namespace ImmersiveVREnvironment.Classroom
{
    /// <summary>
    /// Listens to Firebase for the kicked flag on this student's participant node.
    /// When the teacher kicks the student from Android, this script detects it
    /// and returns the student to the main menu.
    /// Firebase path: sessions/{roomCode}/participants/{userId}/kicked
    /// Also listens for session status = "closed" to handle teacher ending class.
    /// </summary>
    public sealed class KickManager : MonoBehaviour
    {
        private static bool _created;
        private bool _isProcessingKick;

        // Firebase dependencies loaded lazily to allow compilation with missing using directives below
        private Firebase.Database.DatabaseReference _kickRef;
        private Firebase.Database.DatabaseReference _sessionEndRef;

        [RuntimeInitializeOnLoadMethod(RuntimeInitializeLoadType.AfterSceneLoad)]
        private static void Create()
        {
            if (_created) return;
            _created = true;
            DontDestroyOnLoad(
                new GameObject(nameof(KickManager))
                    .AddComponent<KickManager>()
                    .gameObject
            );
        }

        private void Start()
        {
            FirebaseUnityBootstrap.RunWhenReady(InitializeFirebaseListeners);
        }

        private void InitializeFirebaseListeners()
        {
            AndroidIntentReceiver.ReadIntent();

            // Only students can be kicked — teachers skip this listener
            if (AndroidIntentReceiver.SharedIsTeacher)
            {
                Debug.Log("[KickManager] Teacher session — kick listener disabled.");
                return;
            }

            var roomCode = AndroidIntentReceiver.SharedRoomCode;
            var userId   = AndroidIntentReceiver.SharedUserId;

            if (string.IsNullOrEmpty(roomCode) || string.IsNullOrEmpty(userId))
            {
                Debug.LogWarning("[KickManager] Room code or user ID missing — kick listener disabled.");
                return;
            }

            // Listen for kicked flag on this specific participant node
            _kickRef = Firebase.Database.FirebaseDatabase.DefaultInstance
                .GetReference("sessions")
                .Child(roomCode)
                .Child("participants")
                .Child(userId)
                .Child("kicked");

            _kickRef.ValueChanged += OnKickFlagChanged;

            // Also listen for the session being ended by the teacher
            _sessionEndRef = Firebase.Database.FirebaseDatabase.DefaultInstance
                .GetReference("sessions")
                .Child(roomCode)
                .Child("status");

            _sessionEndRef.ValueChanged += OnSessionStatusChanged;

            Debug.Log($"[KickManager] Listening — session={roomCode}, user={userId}");
        }

        private void OnDestroy()
        {
            if (_kickRef != null)
                _kickRef.ValueChanged -= OnKickFlagChanged;

            if (_sessionEndRef != null)
                _sessionEndRef.ValueChanged -= OnSessionStatusChanged;
        }

        private void OnKickFlagChanged(object sender, Firebase.Database.ValueChangedEventArgs args)
        {
            if (_isProcessingKick) return;

            bool isKicked = args.Snapshot != null
                            && args.Snapshot.Exists
                            && args.Snapshot.Value is bool b && b;

            if (!isKicked) return;

            _isProcessingKick = true;
            Debug.Log("[KickManager] Kicked by teacher. Returning to main menu.");

            UnityMainThreadDispatcher.Instance().Enqueue(() =>
            {
                ActivateNotification("KickNotificationCanvas");
                Invoke(nameof(ExitVrApplication), 2f);
            });
        }

        private void OnSessionStatusChanged(object sender, Firebase.Database.ValueChangedEventArgs args)
        {
            if (_isProcessingKick) return;

            bool sessionClosed = args.Snapshot != null
                                 && args.Snapshot.Exists
                                 && args.Snapshot.Value?.ToString() == "closed";

            if (!sessionClosed) return;

            _isProcessingKick = true;
            Debug.Log("[KickManager] Session ended by teacher. Returning to main menu.");

            UnityMainThreadDispatcher.Instance().Enqueue(() =>
            {
                ActivateNotification("SessionEndedCanvas");
                Invoke(nameof(ExitVrApplication), 2f);
            });
        }

        private static void ActivateNotification(string canvasName)
        {
            // Activate a UI canvas if it exists in the scene (optional but nice)
            var ui = GameObject.Find(canvasName);
            if (ui != null) ui.SetActive(true);
        }

        private void ExitVrApplication()
        {
            _created = false; // Allow re-creation next session

            // Gracefully disconnect from Photon Fusion
            var runner = FindObjectOfType<NetworkRunner>();
            if (runner != null)
            {
                runner.Shutdown();
            }

            // Destroy persistent Singletons so they don't linger in the Main Menu
            if (AgoraVoiceManager.Instance != null)
            {
                Destroy(AgoraVoiceManager.Instance.gameObject);
            }
            
            var muteSync = FindObjectOfType<FirebaseAudioMuteSync>();
            if (muteSync != null)
            {
                Destroy(muteSync.gameObject);
            }

#if UNITY_ANDROID && !UNITY_EDITOR
            // Unity was launched from the student Android app. Closing the VR
            // process returns the student to that existing 2D session screen.
            Application.Quit();
#else
            Debug.Log("[KickManager] VR exit requested (Application.Quit is ignored in the Editor).");
#endif
        }
    }
}
