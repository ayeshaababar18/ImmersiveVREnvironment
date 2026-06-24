using System;
using UnityEngine;
using UnityEngine.SceneManagement;

namespace ImmersiveVREnvironment.Avatar
{
    public class AvatarSelectionManager : MonoBehaviour
    {
        [Header("Avatar Models / Prefabs")]
        public GameObject[] avatarPrefabs;

        [Header("Preview Settings")]
        public Transform previewTransform;

        [Header("Scene Transition")]
        [Tooltip("Scene to load when the player confirms their avatar")]
        public string classroomSceneName = "SampleScene";

        // UI scripts subscribe to this to refresh the "Avatar X of Y" counter
        public event Action onAvatarChanged;

        private int currentIndex = 0;
        private GameObject currentPreviewInstance;

        private void Start()
        {
            if (avatarPrefabs == null || avatarPrefabs.Length == 0)
            {
                Debug.LogWarning("[AvatarSelectionManager] No avatar prefabs assigned.");
                return;
            }

            // Android Intent takes priority over saved PlayerPrefs
            int intentID = AndroidIntentReceiver.SharedAvatarID;
            currentIndex = (intentID > 0 && intentID < avatarPrefabs.Length)
                ? intentID
                : Mathf.Clamp(PlayerPrefs.GetInt("SelectedAvatarID", 0), 0, avatarPrefabs.Length - 1);

            UpdatePreview();
        }

        // ── Accessors for UI ────────────────────────────────────────────
        public int GetCurrentIndex() => currentIndex;
        public int GetAvatarCount()  => avatarPrefabs != null ? avatarPrefabs.Length : 0;

        // ── Navigation ──────────────────────────────────────────────────
        public void NextAvatar()
        {
            if (avatarPrefabs == null || avatarPrefabs.Length == 0) return;
            currentIndex = (currentIndex + 1) % avatarPrefabs.Length;
            UpdatePreview();
            onAvatarChanged?.Invoke();
        }

        public void PreviousAvatar()
        {
            if (avatarPrefabs == null || avatarPrefabs.Length == 0) return;
            currentIndex = (currentIndex - 1 + avatarPrefabs.Length) % avatarPrefabs.Length;
            UpdatePreview();
            onAvatarChanged?.Invoke();
        }

        // ── Confirm ─────────────────────────────────────────────────────
        public void ConfirmSelection()
        {
            PlayerPrefs.SetInt("SelectedAvatarID", currentIndex);
            PlayerPrefs.Save();
            Debug.Log($"[AvatarSelectionManager] Confirmed avatar {currentIndex}. Loading {classroomSceneName}.");
            SceneManager.LoadScene(classroomSceneName);
        }

        // ── Preview ─────────────────────────────────────────────────────
        private void UpdatePreview()
        {
            if (currentPreviewInstance != null)
                Destroy(currentPreviewInstance);

            if (previewTransform == null || avatarPrefabs[currentIndex] == null) return;

            currentPreviewInstance = Instantiate(
                avatarPrefabs[currentIndex],
                previewTransform.position,
                previewTransform.rotation,
                previewTransform);

            currentPreviewInstance.transform.localPosition = Vector3.zero;
            currentPreviewInstance.transform.localRotation = Quaternion.identity;
        }
    }
}
