// =============================================================================
// LaserPointerReceiver.cs — E4-US6: Virtual Laser Pointer (Student Side)
// =============================================================================
// Listens to Firebase laserPointer node.
// When active=true, shows a red dot on the ClassroomProjectorScreen at the
// stored UV position (x, y in 0-1 range projected onto the screen quad).
// =============================================================================

using Firebase.Database;
using UnityEngine;

namespace ImmersiveVREnvironment.Classroom
{
    public sealed class LaserPointerReceiver : MonoBehaviour
    {
        [Header("References")]
        [Tooltip("The projector screen Renderer (ClassroomProjectorScreen).")]
        public Renderer projectorScreen;

        [Tooltip("Small red dot GameObject to position on the projector.")]
        public GameObject laserDot;

        private DatabaseReference _laserRef;

        private void Start()
        {
            FirebaseUnityBootstrap.RunWhenReady(InitializeFirebaseListener);
        }

        private void InitializeFirebaseListener()
        {
            AndroidIntentReceiver.ReadIntent();

            string roomCode = AndroidIntentReceiver.SharedRoomCode;
            if (string.IsNullOrEmpty(roomCode))
            {
                Debug.LogWarning("[LaserReceiver] No room code — receiver disabled.");
                enabled = false;
                return;
            }

            // Auto-find projector screen if not assigned
            if (projectorScreen == null)
            {
                var go = GameObject.Find("ClassroomProjectorScreen");
                if (go != null) projectorScreen = go.GetComponent<Renderer>();
            }

            _laserRef = FirebaseDatabase.DefaultInstance
                .GetReference("sessions")
                .Child(roomCode)
                .Child("laserPointer");

            _laserRef.ValueChanged += OnLaserChanged;

            if (laserDot != null) laserDot.SetActive(false);
        }

        private void OnDestroy()
        {
            if (_laserRef != null)
                _laserRef.ValueChanged -= OnLaserChanged;
        }

        private void OnLaserChanged(object sender, ValueChangedEventArgs args)
        {
            if (args.Snapshot == null || !args.Snapshot.Exists)
            {
                UnityMainThreadDispatcher.Instance().Enqueue(() =>
                {
                    if (laserDot != null) laserDot.SetActive(false);
                });
                return;
            }

            bool active = false;
            float x = 0f, y = 0f;

            var activeSnap = args.Snapshot.Child("active");
            if (activeSnap.Exists && activeSnap.Value is bool b) active = b;

            if (args.Snapshot.Child("x").Value != null)
                float.TryParse(args.Snapshot.Child("x").Value.ToString(), out x);
            if (args.Snapshot.Child("y").Value != null)
                float.TryParse(args.Snapshot.Child("y").Value.ToString(), out y);

            float capturedX = x, capturedY = y;
            bool capturedActive = active;

            UnityMainThreadDispatcher.Instance().Enqueue(() =>
            {
                if (laserDot == null || projectorScreen == null) return;

                laserDot.SetActive(capturedActive);

                if (capturedActive)
                {
                    // Convert UV (0-1) to world position on projector quad
                    Bounds bounds = projectorScreen.bounds;
                    Vector3 worldPos = new Vector3(
                        Mathf.Lerp(bounds.min.x, bounds.max.x, capturedX),
                        Mathf.Lerp(bounds.min.y, bounds.max.y, capturedY),
                        bounds.center.z - 0.02f // Slightly in front
                    );
                    laserDot.transform.position = worldPos;
                }
            });
        }
    }
}
