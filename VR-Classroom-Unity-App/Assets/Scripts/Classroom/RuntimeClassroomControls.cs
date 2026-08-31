using UnityEngine;
using UnityEngine.UI;
using ImmersiveVREnvironment.Classroom;

/// <summary>Phone-friendly VR classroom controls attached to the user's view.</summary>
public sealed class RuntimeClassroomControls : MonoBehaviour
{
    private Canvas _canvas;
    private Text _micLabel;
    private Text _handLabel;
    private bool _muted;
    private bool _built;

    [RuntimeInitializeOnLoadMethod(RuntimeInitializeLoadType.AfterSceneLoad)]
    private static void Create()
    {
        if (FindObjectOfType<RuntimeClassroomControls>() != null) return;
        var go = new GameObject(nameof(RuntimeClassroomControls));
        go.AddComponent<RuntimeClassroomControls>();
    }

    private void Start()
    {
        BuildSidePanel();
    }

    private void BuildSidePanel()
    {
        var camera = Camera.main;
        if (camera == null) return;

        var eventSystem = FindObjectOfType<UnityEngine.EventSystems.EventSystem>();
        if (eventSystem == null)
        {
            var eventGo = new GameObject("VRInputEventSystem");
            eventSystem = eventGo.AddComponent<UnityEngine.EventSystems.EventSystem>();
            eventGo.AddComponent<UnityEngine.EventSystems.StandaloneInputModule>();
        }

        var canvasGo = new GameObject("VRClassroomSideControls");
        canvasGo.transform.SetParent(camera.transform, false);
        canvasGo.transform.localPosition = new Vector3(0.32f, -0.02f, 0.78f);
        canvasGo.transform.localRotation = Quaternion.identity;
        _canvas = canvasGo.AddComponent<Canvas>();
        _canvas.renderMode = RenderMode.WorldSpace;
        _canvas.sortingOrder = 50;
        canvasGo.AddComponent<GraphicRaycaster>();
        var canvasRect = canvasGo.GetComponent<RectTransform>();
        canvasRect.sizeDelta = new Vector2(290f, 500f);
        canvasRect.localScale = Vector3.one * 0.0020f;

        var panel = CreateImage(canvasGo.transform, "Panel", new Vector2(290f, 500f), new Color(0.035f, 0.055f, 0.12f, 0.94f));
        panel.GetComponent<RectTransform>().anchoredPosition = Vector2.zero;
        CreateText(panel.transform, "VR CLASSROOM", 22, new Vector2(0, 210), Color.white);
        CreateText(panel.transform, "Class controls", 14, new Vector2(0, 178), new Color(0.65f, 0.75f, 0.9f));

        _micLabel = CreateButton(panel.transform, "Microphone On", new Vector2(0, 112), ToggleMicrophone, new Color(0.15f, 0.35f, 0.8f));
        _handLabel = CreateButton(panel.transform, "Raise Hand", new Vector2(0, 42), RaiseHand, new Color(0.05f, 0.48f, 0.55f));
        CreateButton(panel.transform, "Whiteboard", new Vector2(0, -28), FocusWhiteboard, new Color(0.18f, 0.25f, 0.42f));
        CreateButton(panel.transform, "Leave Classroom", new Vector2(0, -108), LeaveClassroom, new Color(0.65f, 0.12f, 0.16f));
        CreateText(panel.transform, "Tap a button to control your classroom", 12, new Vector2(0, -215), new Color(0.55f, 0.62f, 0.75f));
        _built = true;
    }

    private static GameObject CreateImage(Transform parent, string name, Vector2 size, Color color)
    {
        var go = new GameObject(name);
        go.transform.SetParent(parent, false);
        var image = go.AddComponent<Image>();
        image.color = color;
        var rect = go.GetComponent<RectTransform>();
        rect.sizeDelta = size;
        return go;
    }

    private static Text CreateText(Transform parent, string value, int size, Vector2 pos, Color color)
    {
        var go = new GameObject("Text_" + value.Replace(" ", "").Replace("/", ""));
        go.transform.SetParent(parent, false);
        var text = go.AddComponent<Text>();
        text.text = value;
        text.font = Resources.GetBuiltinResource<Font>("LegacyRuntime.ttf");
        text.fontSize = size;
        text.color = color;
        text.alignment = TextAnchor.MiddleCenter;
        var rect = go.GetComponent<RectTransform>();
        rect.sizeDelta = new Vector2(260f, 40f);
        rect.anchoredPosition = pos;
        return text;
    }

    private static Text CreateButton(Transform parent, string value, Vector2 pos, UnityEngine.Events.UnityAction action, Color color)
    {
        var go = CreateImage(parent, "Button_" + value.Replace(" ", "").Replace("/", ""), new Vector2(250f, 62f), color);
        var rect = go.GetComponent<RectTransform>();
        rect.anchoredPosition = pos;
        var button = go.AddComponent<Button>();
        button.targetGraphic = go.GetComponent<Image>();
        button.onClick.AddListener(action);
        var label = CreateText(go.transform, value, 18, Vector2.zero, Color.white);
        return label;
    }

    private void ToggleMicrophone()
    {
        _muted = !_muted;
        AgoraVoiceManager.Instance?.SetMuted(_muted);
        if (_micLabel != null) _micLabel.text = _muted ? "Microphone Off" : "Microphone On";
    }

    private void RaiseHand()
    {
        FindObjectOfType<RaiseHandManager>()?.ToggleHand();
        if (_handLabel != null) _handLabel.text = "Hand Updated";
    }

    private void FocusWhiteboard()
    {
        var board = GameObject.Find("ClassroomWhiteboard");
        var camera = Camera.main;
        if (board == null || camera == null) return;
        var direction = board.transform.position - camera.transform.position;
        if (direction.sqrMagnitude > 0.01f) camera.transform.rotation = Quaternion.LookRotation(direction.normalized, Vector3.up);
    }

    private void LeaveClassroom()
    {
        var voice = AgoraVoiceManager.Instance;
        if (voice != null) voice.enabled = false;
        Application.Quit();
    }
}