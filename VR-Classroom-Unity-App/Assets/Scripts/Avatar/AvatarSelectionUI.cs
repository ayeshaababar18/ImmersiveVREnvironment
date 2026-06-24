using UnityEngine;
using UnityEngine.UI;
using TMPro;

namespace ImmersiveVREnvironment.Avatar
{
    public class AvatarSelectionUI : MonoBehaviour
    {
        [Header("Manager Reference")]
        public AvatarSelectionManager selectionManager;

        [Header("Navigation Buttons")]
        public Button previousButton;
        public Button nextButton;

        [Header("Action Button")]
        public Button confirmButton;

        [Header("Display Text")]
        public TextMeshProUGUI avatarIndexText;   // "Avatar 2 of 3"
        public TextMeshProUGUI statusText;         // "Loading classroom..." / ""

        private void Start()
        {
            if (selectionManager == null)
                selectionManager = FindAnyObjectByType<AvatarSelectionManager>();

            if (previousButton != null) previousButton.onClick.AddListener(OnPreviousClicked);
            if (nextButton      != null) nextButton.onClick.AddListener(OnNextClicked);
            if (confirmButton   != null) confirmButton.onClick.AddListener(OnConfirmClicked);

            selectionManager.onAvatarChanged += RefreshCounter;

            // Populate counter immediately with the starting selection
            RefreshCounter();
            ClearStatus();
        }

        private void OnDestroy()
        {
            if (selectionManager != null)
                selectionManager.onAvatarChanged -= RefreshCounter;
        }

        private void OnPreviousClicked()
        {
            selectionManager?.PreviousAvatar();
            ClearStatus();
        }

        private void OnNextClicked()
        {
            selectionManager?.NextAvatar();
            ClearStatus();
        }

        private void OnConfirmClicked()
        {
            SetStatus("Loading classroom...");
            if (confirmButton != null) confirmButton.interactable = false;
            selectionManager?.ConfirmSelection();
        }

        private void RefreshCounter()
        {
            if (avatarIndexText == null || selectionManager == null) return;
            avatarIndexText.text = $"Avatar {selectionManager.GetCurrentIndex() + 1} of {selectionManager.GetAvatarCount()}";
        }

        private void SetStatus(string message)
        {
            if (statusText != null) statusText.text = message;
        }

        private void ClearStatus()
        {
            if (statusText != null) statusText.text = "";
        }
    }
}
