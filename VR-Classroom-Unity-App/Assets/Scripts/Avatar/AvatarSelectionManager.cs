using UnityEngine;

namespace ImmersiveVREnvironment.Avatar
{
    public class AvatarSelectionManager : MonoBehaviour
    {
        [Header("Avatar Models/Prefabs")]
        public GameObject[] avatarPrefabs;
        
        [Header("Preview Settings")]
        public Transform previewTransform;
        
        private int currentIndex = 0;
        private GameObject currentPreviewInstance;

        private void Start()
        {
            // Load saved avatar index if it exists, otherwise default to 0
            currentIndex = PlayerPrefs.GetInt("SelectedAvatarID", 0);
            
            // Validate index
            if (avatarPrefabs == null || avatarPrefabs.Length == 0)
            {
                Debug.LogWarning("No avatar prefabs assigned to AvatarSelectionManager.");
                return;
            }
            
            if (currentIndex >= avatarPrefabs.Length)
            {
                currentIndex = 0;
            }
            
            UpdatePreview();
        }

        public void NextAvatar()
        {
            if (avatarPrefabs == null || avatarPrefabs.Length == 0) return;
            
            currentIndex++;
            if (currentIndex >= avatarPrefabs.Length)
                currentIndex = 0;
                
            UpdatePreview();
        }

        public void PreviousAvatar()
        {
            if (avatarPrefabs == null || avatarPrefabs.Length == 0) return;
            
            currentIndex--;
            if (currentIndex < 0)
                currentIndex = avatarPrefabs.Length - 1;
                
            UpdatePreview();
        }

        public void ConfirmSelection()
        {
            PlayerPrefs.SetInt("SelectedAvatarID", currentIndex);
            PlayerPrefs.Save();
            Debug.Log($"[AvatarSelectionManager] Saved Avatar ID: {currentIndex}");
        }

        private void UpdatePreview()
        {
            if (currentPreviewInstance != null)
            {
                Destroy(currentPreviewInstance);
            }
            
            if (avatarPrefabs[currentIndex] != null && previewTransform != null)
            {
                currentPreviewInstance = Instantiate(avatarPrefabs[currentIndex], previewTransform.position, previewTransform.rotation, previewTransform);
                
                // Ensure it scales correctly based on parent
                currentPreviewInstance.transform.localPosition = Vector3.zero;
                currentPreviewInstance.transform.localRotation = Quaternion.identity;
            }
        }
    }
}
