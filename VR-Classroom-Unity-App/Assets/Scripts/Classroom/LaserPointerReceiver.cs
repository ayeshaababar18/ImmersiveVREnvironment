// =============================================================================
// LaserPointerReceiver.cs — E4-US6: Virtual Laser Pointer (Student Side)
// =============================================================================
// Listens to Firebase laserPointer node.
// When active=true, shows a red dot on the ClassroomProjectorScreen at the
// stored UV position (x, y in 0-1 range projected onto the screen quad).
// =============================================================================

using Firebase.Database;
using System.Collections;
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
        private Coroutine _laserWatch;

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

            if (FirebaseRestDatabase.Instance != null)
            {
                _laserWatch = FirebaseRestDatabase.Instance.Watch($"sessions/{roomCode}/laserPointer", 0.25f, OnRestLaserChanged);
                if (laserDot != null) laserDot.SetActive(false);
                return;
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
            if (FirebaseRestDatabase.Instance != null) FirebaseRestDatabase.Instance.StopWatch(_laserWatch);
            if (_laserRef != null)
                _laserRef.ValueChanged -= OnLaserChanged;
        }

        private void OnRestLaserChanged(object value)
        {
            var data = value as IDictionary;
            bool active = data != null && data["active"] is bool b && b;
            float x = ParseFloat(data?["x"]), y = ParseFloat(data?["y"]);
            ApplyLaser(active, x, y);
        }

        private static float ParseFloat(object value) => value != null && float.TryParse(value.ToString(), out float result) ? result : 0f;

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

            UnityMainThreadDispatcher.Instance().Enqueue(() => ApplyLaser(capturedActive, capturedX, capturedY));
        }

        private void ApplyLaser(bool active, float x, float y)
        {
            if (laserDot == null || projectorScreen == null) return;
            laserDot.SetActive(active);
            if (!active) return;
            Bounds bounds = projectorScreen.bounds;
            laserDot.transform.position = new Vector3(
                Mathf.Lerp(bounds.min.x, bounds.max.x, x),
                Mathf.Lerp(bounds.min.y, bounds.max.y, y),
                bounds.center.z - 0.02f);

        }
    }
}
