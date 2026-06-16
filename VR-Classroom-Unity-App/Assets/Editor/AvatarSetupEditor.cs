using UnityEditor;
using UnityEngine;
using UnityEngine.UI;
using TMPro;

#if UNITY_EDITOR
namespace ImmersiveVREnvironment.Avatar.Editor
{
    public class AvatarSetupEditor : EditorWindow
    {
        [MenuItem("ImmersiveVR/Setup Professional Wardrobe")]
        public static void SetupAvatarWardrobe()
        {
            // 1. Root & Lighting
            GameObject wardrobeRoot = new GameObject("AvatarWardrobe_Pro");
            
            // Setup Preview Platform
            GameObject platform = GameObject.CreatePrimitive(PrimitiveType.Cylinder);
            platform.name = "PreviewPlatform";
            platform.transform.SetParent(wardrobeRoot.transform);
            platform.transform.localPosition = new Vector3(0, 0, 0);
            platform.transform.localScale = new Vector3(2, 0.1f, 2);
            
            // Create Preview Transform Anchor
            GameObject previewAnchor = new GameObject("PreviewAnchor");
            previewAnchor.transform.SetParent(wardrobeRoot.transform);
            previewAnchor.transform.localPosition = new Vector3(0, 0.1f, 0);

            // 2. Setup Manager
            AvatarSelectionManager manager = wardrobeRoot.AddComponent<AvatarSelectionManager>();
            manager.previewTransform = previewAnchor.transform;
            
            // Generate Placeholder Prefabs
            GameObject placeholder1 = CreateColoredCapsule("Avatar_Red", Color.red);
            GameObject placeholder2 = CreateColoredCapsule("Avatar_Blue", Color.blue);
            GameObject placeholder3 = CreateColoredCapsule("Avatar_Green", Color.green);
            
            manager.avatarPrefabs = new GameObject[] { placeholder1, placeholder2, placeholder3 };

            // Hide placeholders from hierarchy
            placeholder1.SetActive(false);
            placeholder2.SetActive(false);
            placeholder3.SetActive(false);

            // 3. UI Canvas (Glassmorphic Overlay)
            GameObject canvasGO = new GameObject("WardrobeCanvasOverlay");
            canvasGO.transform.SetParent(wardrobeRoot.transform);
            Canvas canvas = canvasGO.AddComponent<Canvas>();
            canvas.renderMode = RenderMode.WorldSpace;
            canvasGO.AddComponent<CanvasScaler>();
            canvasGO.AddComponent<GraphicRaycaster>();
            
            RectTransform canvasRect = canvasGO.GetComponent<RectTransform>();
            canvasRect.sizeDelta = new Vector2(800, 600);
            canvasRect.localScale = new Vector3(0.01f, 0.01f, 0.01f);
            canvasRect.localPosition = new Vector3(2.5f, 1.5f, 2f); // Offset to the side for professional look
            canvasRect.localRotation = Quaternion.Euler(0, -35, 0);

            // Add EventSystem if missing
            if (FindObjectOfType<UnityEngine.EventSystems.EventSystem>() == null)
            {
                GameObject eventSystem = new GameObject("EventSystem");
                eventSystem.AddComponent<UnityEngine.EventSystems.EventSystem>();
                eventSystem.AddComponent<UnityEngine.EventSystems.StandaloneInputModule>();
            }

            // Create Dark Glass Panel Background
            GameObject panelGO = new GameObject("GlassPanel");
            panelGO.transform.SetParent(canvasGO.transform, false);
            Image panelImg = panelGO.AddComponent<Image>();
            panelImg.color = new Color(0.1f, 0.1f, 0.1f, 0.85f);
            RectTransform panelRect = panelGO.GetComponent<RectTransform>();
            panelRect.anchorMin = Vector2.zero;
            panelRect.anchorMax = Vector2.one;
            panelRect.sizeDelta = Vector2.zero;

            // Title
            GameObject titleGO = new GameObject("Txt_Title");
            titleGO.transform.SetParent(canvasGO.transform, false);
            TextMeshProUGUI titleText = titleGO.AddComponent<TextMeshProUGUI>();
            titleText.text = "SELECT YOUR AVATAR";
            titleText.alignment = TextAlignmentOptions.Center;
            titleText.color = Color.white;
            titleText.fontSize = 48;
            titleText.fontStyle = FontStyles.Bold;
            titleText.rectTransform.anchoredPosition = new Vector2(0, 220);
            titleText.rectTransform.sizeDelta = new Vector2(600, 80);

            // Create Buttons
            Button btnPrev = CreateButton(canvasGO.transform, "Btn_Previous", "<", new Vector2(-150, 0), new Vector2(100, 100));
            Button btnNext = CreateButton(canvasGO.transform, "Btn_Next", ">", new Vector2(150, 0), new Vector2(100, 100));
            Button btnConfirm = CreateButton(canvasGO.transform, "Btn_Confirm", "CONFIRM", new Vector2(0, -200), new Vector2(300, 80));
            
            // Create Status Text
            GameObject statusTextGO = new GameObject("Txt_Status");
            statusTextGO.transform.SetParent(canvasGO.transform, false);
            TextMeshProUGUI statusText = statusTextGO.AddComponent<TextMeshProUGUI>();
            statusText.text = "";
            statusText.alignment = TextAlignmentOptions.Center;
            statusText.color = Color.green;
            statusText.rectTransform.anchoredPosition = new Vector2(0, -100);
            statusText.rectTransform.sizeDelta = new Vector2(400, 50);

            // 4. Setup UI Script
            AvatarSelectionUI uiScript = canvasGO.AddComponent<AvatarSelectionUI>();
            uiScript.selectionManager = manager;
            uiScript.previousButton = btnPrev;
            uiScript.nextButton = btnNext;
            uiScript.confirmButton = btnConfirm;
            uiScript.statusText = statusText;

            // 5. Select the root object in Editor
            Selection.activeGameObject = wardrobeRoot;
            Debug.Log("Professional Avatar Wardrobe generated successfully!");
        }

        private static GameObject CreateColoredCapsule(string name, Color color)
        {
            GameObject capsule = GameObject.CreatePrimitive(PrimitiveType.Capsule);
            capsule.name = name;
            Renderer rend = capsule.GetComponent<Renderer>();
            Material mat = new Material(Shader.Find("Standard"));
            mat.color = color;
            rend.material = mat;
            return capsule;
        }

        private static Button CreateButton(Transform parent, string name, string labelText, Vector2 pos, Vector2 size)
        {
            GameObject btnGO = new GameObject(name);
            btnGO.transform.SetParent(parent, false);
            
            Image img = btnGO.AddComponent<Image>();
            img.color = new Color(0.3f, 0.3f, 0.3f, 1f); 
            
            Button btn = btnGO.AddComponent<Button>();
            
            RectTransform rect = btnGO.GetComponent<RectTransform>();
            rect.anchoredPosition = pos;
            rect.sizeDelta = size;
            
            GameObject textGO = new GameObject("Text");
            textGO.transform.SetParent(btnGO.transform, false);
            TextMeshProUGUI tmpText = textGO.AddComponent<TextMeshProUGUI>();
            tmpText.text = labelText;
            tmpText.color = Color.white;
            tmpText.fontSize = 32;
            tmpText.fontStyle = FontStyles.Bold;
            tmpText.alignment = TextAlignmentOptions.Center;
            
            RectTransform textRect = textGO.GetComponent<RectTransform>();
            textRect.anchorMin = Vector2.zero;
            textRect.anchorMax = Vector2.one;
            textRect.offsetMin = Vector2.zero;
            textRect.offsetMax = Vector2.zero;
            
            return btn;
        }
    }
}
#endif
