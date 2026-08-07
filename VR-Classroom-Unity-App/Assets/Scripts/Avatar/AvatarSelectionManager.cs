// =============================================================================
// AvatarSelectionManager.cs — Loads the correct avatar model in VR
// =============================================================================
// Two modes:
//   1. Selection Scene (Dashboard): Shows a carousel for the user to pick an avatar.
//   2. Classroom VR Scene:          Reads the avatar ID from AndroidIntentReceiver
//      (which got it from the Android app's Intent) and spawns the correct model.
//
// Assign avatar prefabs in order (index 0, 1, 2...) in the Inspector.
// =============================================================================

using UnityEngine;

namespace ImmersiveVREnvironment.Avatar
{
    public class AvatarSelectionManager : MonoBehaviour
    {
        [Header("Avatar Models / Prefabs")]
        [Tooltip("Drag avatar prefabs here in order. Index 0 = first avatar, etc.")]
        public GameObject[] avatarPrefabs;

        [Header("Spawn / Preview Point")]
        [Tooltip("Where to spawn/preview the selected avatar.")]
        public Transform spawnTransform;

        [Header("Mode")]
        [Tooltip("If true, this is the VR Classroom scene — skip selection UI and load avatar from Intent.")]
        public bool isClassroomScene = false;

        private int _currentIndex = 0;
        private GameObject _currentInstance;

        private void Start()
        {
            if (avatarPrefabs == null || avatarPrefabs.Length == 0)
            {
                Debug.LogWarning("[AvatarSelectionManager] No avatar prefabs assigned.");
                return;
            }

            if (isClassroomScene)
            {
                // In VR classroom: read avatar ID from Android Intent
                string avatarStr = AndroidIntentReceiver.SharedAvatarString;
                _currentIndex = MapAvatarStringToIndex(avatarStr);
                
                // Keep the clamp just in case prefabs list is smaller than mapped index
                _currentIndex = Mathf.Clamp(_currentIndex, 0, avatarPrefabs.Length - 1);
                Debug.Log($"[AvatarSelectionManager] Classroom mode — loading avatar index {_currentIndex} from Intent ({avatarStr}).");
            }
            else
            {
                // In selection/dashboard scene: load last saved choice
                _currentIndex = PlayerPrefs.GetInt("SelectedAvatarID", 0);
                _currentIndex = Mathf.Clamp(_currentIndex, 0, avatarPrefabs.Length - 1);
            }

            SpawnAvatar();
        }

        // ── Dashboard Selection UI ────────────────────────────────────────────

        public void NextAvatar()
        {
            if (isClassroomScene) return; // No cycling in classroom
            _currentIndex = (_currentIndex + 1) % avatarPrefabs.Length;
            SpawnAvatar();
        }

        public void PreviousAvatar()
        {
            if (isClassroomScene) return;
            _currentIndex = (_currentIndex - 1 + avatarPrefabs.Length) % avatarPrefabs.Length;
            SpawnAvatar();
        }

        public void ConfirmSelection()
        {
            PlayerPrefs.SetInt("SelectedAvatarID", _currentIndex);
            PlayerPrefs.Save();
            Debug.Log($"[AvatarSelectionManager] Avatar {_currentIndex} saved.");
        }

        // ── Spawning ─────────────────────────────────────────────────────────

        private void SpawnAvatar()
        {
            if (_currentInstance != null)
                Destroy(_currentInstance);

            if (avatarPrefabs[_currentIndex] == null) return;

            Vector3 pos = spawnTransform != null ? spawnTransform.position : transform.position;
            Quaternion rot = spawnTransform != null ? spawnTransform.rotation : transform.rotation;
            Transform parent = spawnTransform != null ? spawnTransform : transform;

            _currentInstance = Instantiate(avatarPrefabs[_currentIndex], pos, rot, parent);
            _currentInstance.transform.localPosition = Vector3.zero;
            _currentInstance.transform.localRotation = Quaternion.identity;

            Debug.Log($"[AvatarSelectionManager] Spawned avatar index {_currentIndex}: {avatarPrefabs[_currentIndex].name}");
        }

        private int MapAvatarStringToIndex(string avatarName)
        {
            if (string.IsNullOrEmpty(avatarName)) return 0;
            switch (avatarName)
            {
                case "Avatar Alpha": return 0;
                case "Avatar Beta": return 1;
                case "Avatar Gamma": return 2;
                case "Avatar Delta": return 3;
                default: return 0;
            }
        }
    }
}
