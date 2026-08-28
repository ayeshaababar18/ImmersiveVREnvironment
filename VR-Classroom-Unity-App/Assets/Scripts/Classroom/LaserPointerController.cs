// =============================================================================
// LaserPointerController.cs — E4-US6: Virtual Laser Pointer (Teacher Side)
// =============================================================================
// Only active when SharedIsTeacher = true.
// Hold the screen / Cardboard button to activate the laser.
// Raycast forward from Main Camera -> if hits ClassroomProjectorScreen,
// writes normalised UV hit (x, y) + active=true to Firebase.
// On release, sets active=false so students' dots disappear.
// =============================================================================

using Firebase.Database;
using UnityEngine;

namespace ImmersiveVREnvironment.Classroom
{
    public sealed class LaserPointerController : MonoBehaviour
    {
        [Header("Visuals")]
        [Tooltip("A small red sphere/quad at the local hit point.")]
        public GameObject localDotPrefab;

        [Tooltip("Max distance for the laser raycast.")]
        public float maxDistance = 30f;

        [Tooltip("Layer mask for the projector screen. Set to 'Default' if unsure.")]
        public LayerMask projectorLayerMask = ~0;

        private GameObject _localDot;
        private DatabaseReference _laserRef;
        private bool _isPointing;
        private bool _firebaseReady;
        private string _laserPath;

        private void Start()
        {
            FirebaseUnityBootstrap.RunWhenReady(InitializeFirebaseReference);
        }

        private void InitializeFirebaseReference()
        {
            AndroidIntentReceiver.ReadIntent();

            // Only teachers control the laser
            if (!AndroidIntentReceiver.SharedIsTeacher)
            {
                Debug.Log("[LaserPointer] Student — laser controller disabled.");
                enabled = false;
                return;
            }

            string roomCode = AndroidIntentReceiver.SharedRoomCode;
            if (string.IsNullOrEmpty(roomCode))
            {
                Debug.LogWarning("[LaserPointer] No room code — laser disabled.");
                enabled = false;
                return;
            }

            _laserPath = $"sessions/{roomCode}/laserPointer";
            if (FirebaseRestDatabase.Instance != null) { _firebaseReady = true; CreateLocalDot(); return; }
            _laserRef = FirebaseDatabase.DefaultInstance
                .GetReference("sessions")
                .Child(roomCode)
                .Child("laserPointer");

            _firebaseReady = true;

            CreateLocalDot();
        }

        private void CreateLocalDot()
        {
            if (localDotPrefab != null)
            {
                _localDot = Instantiate(localDotPrefab);
                _localDot.SetActive(false);
            }
        }

        private void OnDestroy()
        {
            if (_isPointing && _firebaseReady)
                ClearLaser();
        }

        private void Update()
        {
            // Activate on held tap (Cardboard button = mouse button 0, or Space in Editor)
            bool held = Input.GetMouseButton(0) || Input.GetKey(KeyCode.Space);

            if (held)
                DoRaycast();
            else if (_isPointing)
                ReleaseLaser();
        }

        private void DoRaycast()
        {
            Camera cam = Camera.main;
            if (cam == null) return;

            Ray ray = new Ray(cam.transform.position, cam.transform.forward);

            if (Physics.Raycast(ray, out RaycastHit hit, maxDistance, projectorLayerMask))
            {
                // Only activate if hitting the projector screen
                if (!hit.collider.CompareTag("ProjectorScreen") &&
                    hit.collider.gameObject.name != "ClassroomProjectorScreen") return;

                Vector2 uv = hit.textureCoord;
                _isPointing = true;

                // Show local dot
                if (_localDot != null)
                {
                    _localDot.SetActive(true);
                    _localDot.transform.position = hit.point + hit.normal * 0.01f;
                }

                // Sync to Firebase
                if (_firebaseReady)
                {
                    var data = new System.Collections.Generic.Dictionary<string, object>
                    {
                        { "active", true },
                        { "x", (double)uv.x },
                        { "y", (double)uv.y }
                    };
                    if (FirebaseRestDatabase.Instance != null) FirebaseRestDatabase.Instance.Patch(_laserPath, data);
                    else _laserRef.UpdateChildrenAsync(data);
                }
            }
            else
            {
                // Missed the screen
                ReleaseLaser();
            }
        }

        private void ReleaseLaser()
        {
            _isPointing = false;
            if (_localDot != null) _localDot.SetActive(false);
            if (_firebaseReady) ClearLaser();
        }

        private void ClearLaser()
        {
            if (FirebaseRestDatabase.Instance != null) FirebaseRestDatabase.Instance.Put(_laserPath + "/active", false);
            else _laserRef.Child("active").SetValueAsync(false);
        }
    }
}
