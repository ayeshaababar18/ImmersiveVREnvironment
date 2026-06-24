using UnityEngine;
using UnityEngine.UI;
using TMPro;

namespace ImmersiveVREnvironment.Avatar
{
    public class AvatarSelectionUI : MonoBehaviour
    {
        [Header("References")]
        public AvatarSelectionManager selectionManager;
        
        [Header("Cycle Controls")]
        public Button nextButton;
        public Button previousButton;
        
        [Header("Action Buttons")]
        public Button confirmButton;
        public TextMeshProUGUI statusText;

        private void Start()
        {
            if (selectionManager == null)
            {
                selectionManager = FindObjectOfType<AvatarSelectionManager>();
            }

            // Hook up listeners
            if (nextButton != null)
                nextButton.onClick.AddListener(OnNextClicked);
                
            if (previousButton != null)
                previousButton.onClick.AddListener(OnPreviousClicked);
                
            if (confirmButton != null)
                confirmButton.onClick.AddListener(OnConfirmClicked);
        }

        private void OnNextClicked()
        {
            if (selectionManager != null)
            {
                selectionManager.NextAvatar();
                UpdateStatus("");
            }
        }

        private void OnPreviousClicked()
        {
            if (selectionManager != null)
            {
                selectionManager.PreviousAvatar();
                UpdateStatus("");
            }
        }

        private void OnConfirmClicked()
        {
            if (selectionManager != null)
            {
                selectionManager.ConfirmSelection();
                UpdateStatus("Avatar Saved Successfully!");
            }
        }

        private void UpdateStatus(string message)
        {
            if (statusText != null)
            {
                statusText.text = message;
            }
        }
    }
}
