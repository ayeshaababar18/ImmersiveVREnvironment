#if UNITY_EDITOR
using UnityEditor;
using UnityEditor.SceneManagement;
using UnityEngine;
using UnityEngine.EventSystems;
using UnityEngine.UI;
using TMPro;
using ImmersiveVREnvironment.Avatar;

// ============================================================
// ImmersiveVR / Create Avatar Selection Scene
//
// Run this once from the Unity menu bar to generate
// AvatarSelectionScene.unity with the full Avatar UI Canvas
// already wired up.  Placeholder capsule avatars (Blue / Red /
// Green) are created so you can test immediately; swap them
// for your real FBX prefabs in the AvatarSelectionManager
// inspector once the scene is open.
// ============================================================
public class AvatarSetupEditor : EditorWindow
{
    // ── Palette ──────────────────────────────────────────────
    private static readonly Color ColBackground  = new Color(0.07f, 0.07f, 0.12f, 0.93f);
    private static readonly Color ColPanelAccent = new Color(0.12f, 0.14f, 0.22f, 1.00f);
    private static readonly Color ColBtnNav      = new Color(0.18f, 0.22f, 0.38f, 1.00f);
    private static readonly Color ColBtnConfirm  = new Color(0.13f, 0.42f, 0.82f, 1.00f);
    private static readonly Color ColDivider     = new Color(1.00f, 1.00f, 1.00f, 0.12f);
    private static readonly Color ColTextTitle   = Color.white;
    private static readonly Color ColTextCounter = new Color(0.65f, 0.82f, 1.00f, 1.00f);
    private static readonly Color ColTextFooter  = new Color(0.50f, 0.50f, 0.62f, 1.00f);
    private static readonly Color ColTextStatus  = new Color(0.35f, 0.90f, 0.50f, 1.00f);

    // ── Menu entry ───────────────────────────────────────────
    [MenuItem("ImmersiveVR/Create Avatar Selection Scene")]
    public static void CreateAvatarSelectionScene()
    {
        if (!EditorSceneManager.SaveCurrentModifiedScenesIfUserWantsTo()) return;

        var scene = EditorSceneManager.NewScene(NewSceneSetup.EmptyScene, NewSceneMode.Single);

        BuildLight();
        BuildCamera();
        BuildEventSystem();

        GameObject stageRoot   = BuildPreviewStage(out Transform previewAnchor);
        AvatarSelectionManager manager = AttachManager(stageRoot, previewAnchor);
        BuildCanvas(stageRoot.transform, manager);

        const string scenePath = "Assets/Scenes/AvatarSelectionScene.unity";
        EditorSceneManager.SaveScene(scene, scenePath);
        AddSceneToBuildSettings(scenePath);

        Selection.activeGameObject = stageRoot;
        Debug.Log("[AvatarSetupEditor] AvatarSelectionScene.unity created and saved.");
    }

    // ── Scene elements ────────────────────────────────────────

    private static void BuildLight()
    {
        var go    = new GameObject("Directional Light");
        var light = go.AddComponent<Light>();
        light.type      = LightType.Directional;
        light.intensity = 1.2f;
        light.color     = new Color(1f, 0.96f, 0.88f);
        go.transform.rotation = Quaternion.Euler(50f, -30f, 0f);
    }

    private static void BuildCamera()
    {
        var go  = new GameObject("Main Camera");
        var cam = go.AddComponent<Camera>();
        cam.clearFlags       = CameraClearFlags.SolidColor;
        cam.backgroundColor  = new Color(0.06f, 0.06f, 0.10f);
        cam.fieldOfView      = 60f;
        go.tag               = "MainCamera";
        go.transform.position = new Vector3(0f, 1.4f, -3.2f);
        go.transform.rotation = Quaternion.Euler(8f, 0f, 0f);
        go.AddComponent<AudioListener>();
    }

    private static void BuildEventSystem()
    {
        if (Object.FindAnyObjectByType<EventSystem>() != null) return;
        var go = new GameObject("EventSystem");
        go.AddComponent<EventSystem>();
        go.AddComponent<StandaloneInputModule>();
    }

    private static GameObject BuildPreviewStage(out Transform previewAnchor)
    {
        var root = new GameObject("AvatarStage");
        root.transform.position = Vector3.zero;

        // Circular platform the avatar stands on
        var platform              = GameObject.CreatePrimitive(PrimitiveType.Cylinder);
        platform.name             = "PreviewPlatform";
        platform.transform.SetParent(root.transform);
        platform.transform.localPosition = Vector3.zero;
        platform.transform.localScale    = new Vector3(1.8f, 0.07f, 1.8f);
        var platMat                = new Material(Shader.Find("Standard"));
        platMat.color              = new Color(0.14f, 0.14f, 0.22f);
        platform.GetComponent<Renderer>().sharedMaterial = platMat;

        // Glow ring accent (thin torus-style ring via scaled cylinder)
        var ring              = GameObject.CreatePrimitive(PrimitiveType.Cylinder);
        ring.name             = "PlatformRing";
        ring.transform.SetParent(root.transform);
        ring.transform.localPosition = new Vector3(0f, 0.075f, 0f);
        ring.transform.localScale    = new Vector3(1.85f, 0.005f, 1.85f);
        var ringMat           = new Material(Shader.Find("Standard"));
        ringMat.color         = new Color(0.2f, 0.45f, 0.9f);
        ringMat.EnableKeyword("_EMISSION");
        ringMat.SetColor("_EmissionColor", new Color(0.1f, 0.3f, 0.8f) * 1.8f);
        ring.GetComponent<Renderer>().sharedMaterial = ringMat;

        // Preview anchor — avatar prefabs are instantiated here
        var anchor       = new GameObject("PreviewAnchor");
        anchor.transform.SetParent(root.transform);
        anchor.transform.localPosition = new Vector3(0f, 0.15f, 0f);
        previewAnchor    = anchor.transform;

        return root;
    }

    private static AvatarSelectionManager AttachManager(GameObject root, Transform anchor)
    {
        AvatarSelectionManager mgr = root.AddComponent<AvatarSelectionManager>();
        mgr.previewTransform    = anchor;
        mgr.classroomSceneName  = "SampleScene";

        // Placeholder capsule avatars — replace with real prefabs in the Inspector
        var blue  = CreatePlaceholderAvatar("Avatar_Blue",  new Color(0.20f, 0.42f, 0.90f));
        var red   = CreatePlaceholderAvatar("Avatar_Red",   new Color(0.85f, 0.20f, 0.22f));
        var green = CreatePlaceholderAvatar("Avatar_Green", new Color(0.18f, 0.72f, 0.32f));

        mgr.avatarPrefabs = new[] { blue, red, green };

        // These live in the hierarchy as disabled objects for now.
        // Ideally move them to a prefabs folder and assign as proper prefab references.
        blue.SetActive(false);
        red.SetActive(false);
        green.SetActive(false);

        return mgr;
    }

    // ── Canvas ────────────────────────────────────────────────

    private static void BuildCanvas(Transform parent, AvatarSelectionManager manager)
    {
        // Root canvas — World Space so it works in VR / 3D scene
        var canvasGO = new GameObject("AvatarSelectionCanvas");
        canvasGO.transform.SetParent(parent, false);

        var canvas            = canvasGO.AddComponent<Canvas>();
        canvas.renderMode     = RenderMode.WorldSpace;
        canvasGO.AddComponent<CanvasScaler>();
        canvasGO.AddComponent<GraphicRaycaster>();
        canvasGO.AddComponent<UIFader>();

        var cr              = canvasGO.GetComponent<RectTransform>();
        cr.sizeDelta        = new Vector2(780f, 880f);
        cr.localScale       = new Vector3(0.003f, 0.003f, 0.003f);
        cr.localPosition    = new Vector3(1.65f, 1.15f, 0.15f);
        cr.localRotation    = Quaternion.Euler(0f, -18f, 0f);

        // ── Background glass panel ────────────────────────────
        MakeImage("Panel_BG", canvasGO.transform,
            new Vector2(780, 880), Vector2.zero, ColBackground, anchorFill: true);

        // Top accent strip
        MakeImage("Panel_TopAccent", canvasGO.transform,
            new Vector2(780, 70), new Vector2(0, 405), ColPanelAccent);

        // ── Title ─────────────────────────────────────────────
        MakeTMP("Txt_Title", canvasGO.transform,
            "SELECT YOUR AVATAR", 50, FontStyles.Bold, ColTextTitle,
            new Vector2(0, 375), new Vector2(700, 72));

        // ── Counter "Avatar 1 of 3" ───────────────────────────
        var indexTMP = MakeTMP("Txt_Counter", canvasGO.transform,
            "Avatar 1 of 3", 28, FontStyles.Normal, ColTextCounter,
            new Vector2(0, 295), new Vector2(500, 48));

        // ── Divider ───────────────────────────────────────────
        MakeImage("Divider", canvasGO.transform,
            new Vector2(620, 2), new Vector2(0, 262), ColDivider);

        // ── Left / Right nav buttons ──────────────────────────
        var btnPrev = MakeButton("Btn_Previous", canvasGO.transform,
            "◀", new Vector2(-255, 55), new Vector2(115, 115), ColBtnNav, 44);

        var btnNext = MakeButton("Btn_Next", canvasGO.transform,
            "▶", new Vector2(255, 55), new Vector2(115, 115), ColBtnNav, 44);

        // Hint text between the arrows
        MakeTMP("Txt_SwipeHint", canvasGO.transform,
            "tap to browse", 22, FontStyles.Italic, ColTextFooter,
            new Vector2(0, 55), new Vector2(260, 40));

        // ── Confirm button ────────────────────────────────────
        var btnConfirm = MakeButton("Btn_Confirm", canvasGO.transform,
            "CONFIRM  →  ENTER CLASSROOM",
            new Vector2(0, -215), new Vector2(560, 78), ColBtnConfirm, 28);

        // ── Status text ───────────────────────────────────────
        var statusTMP = MakeTMP("Txt_Status", canvasGO.transform,
            "", 26, FontStyles.Italic, ColTextStatus,
            new Vector2(0, -305), new Vector2(560, 48));

        // ── Footer ────────────────────────────────────────────
        MakeTMP("Txt_Footer", canvasGO.transform,
            "◀ ▶  Browse avatars · Confirm to enter the VR classroom",
            20, FontStyles.Normal, ColTextFooter,
            new Vector2(0, -395), new Vector2(680, 38));

        // ── Wire AvatarSelectionUI ────────────────────────────
        var ui                = canvasGO.AddComponent<AvatarSelectionUI>();
        ui.selectionManager   = manager;
        ui.previousButton     = btnPrev;
        ui.nextButton         = btnNext;
        ui.confirmButton      = btnConfirm;
        ui.avatarIndexText    = indexTMP;
        ui.statusText         = statusTMP;
    }

    // ── Factory helpers ───────────────────────────────────────

    private static GameObject CreatePlaceholderAvatar(string name, Color color)
    {
        var go   = GameObject.CreatePrimitive(PrimitiveType.Capsule);
        go.name  = name;
        var mat  = new Material(Shader.Find("Standard"));
        mat.color = color;
        go.GetComponent<Renderer>().sharedMaterial = mat;
        return go;
    }

    private static Image MakeImage(string name, Transform parent,
        Vector2 size, Vector2 pos, Color color, bool anchorFill = false)
    {
        var go  = new GameObject(name);
        go.transform.SetParent(parent, false);
        var img = go.AddComponent<Image>();
        img.color = color;
        var rt  = go.GetComponent<RectTransform>();
        if (anchorFill)
        {
            rt.anchorMin = Vector2.zero;
            rt.anchorMax = Vector2.one;
            rt.sizeDelta = Vector2.zero;
        }
        else
        {
            rt.sizeDelta        = size;
            rt.anchoredPosition = pos;
        }
        return img;
    }

    private static TextMeshProUGUI MakeTMP(string name, Transform parent,
        string text, float fontSize, FontStyles style, Color color,
        Vector2 pos, Vector2 size)
    {
        var go  = new GameObject(name);
        go.transform.SetParent(parent, false);
        var tmp         = go.AddComponent<TextMeshProUGUI>();
        tmp.text        = text;
        tmp.fontSize    = fontSize;
        tmp.fontStyle   = style;
        tmp.color       = color;
        tmp.alignment   = TextAlignmentOptions.Center;
        var rt          = go.GetComponent<RectTransform>();
        rt.sizeDelta        = size;
        rt.anchoredPosition = pos;
        return tmp;
    }

    private static Button MakeButton(string name, Transform parent,
        string label, Vector2 pos, Vector2 size, Color bgColor, int fontSize)
    {
        // Container
        var go  = new GameObject(name);
        go.transform.SetParent(parent, false);

        var img  = go.AddComponent<Image>();
        img.color = bgColor;

        var btn  = go.AddComponent<Button>();
        var cb   = btn.colors;
        cb.highlightedColor = Lighten(bgColor, 0.18f);
        cb.pressedColor     = Darken(bgColor, 0.12f);
        cb.selectedColor    = Lighten(bgColor, 0.08f);
        btn.colors          = cb;

        // Smooth hover/press scale (already used in the rest of the project)
        go.AddComponent<HoverScale>();

        var rt              = go.GetComponent<RectTransform>();
        rt.anchoredPosition = pos;
        rt.sizeDelta        = size;

        // Label
        var textGO  = new GameObject("Label");
        textGO.transform.SetParent(go.transform, false);
        var tmp         = textGO.AddComponent<TextMeshProUGUI>();
        tmp.text        = label;
        tmp.color       = Color.white;
        tmp.fontSize    = fontSize;
        tmp.fontStyle   = FontStyles.Bold;
        tmp.alignment   = TextAlignmentOptions.Center;
        var textRT      = textGO.GetComponent<RectTransform>();
        textRT.anchorMin = Vector2.zero;
        textRT.anchorMax = Vector2.one;
        textRT.offsetMin = new Vector2(8, 0);
        textRT.offsetMax = new Vector2(-8, 0);

        return btn;
    }

    // ── Build-settings registration ───────────────────────────

    private static void AddSceneToBuildSettings(string scenePath)
    {
        var existing = EditorBuildSettings.scenes;
        foreach (var s in existing)
            if (s.path == scenePath) return;

        var updated = new EditorBuildSettingsScene[existing.Length + 1];
        existing.CopyTo(updated, 0);
        updated[existing.Length] = new EditorBuildSettingsScene(scenePath, true);
        EditorBuildSettings.scenes = updated;
        Debug.Log($"[AvatarSetupEditor] Added {scenePath} to Build Settings.");
    }

    // ── Color utilities ───────────────────────────────────────

    private static Color Lighten(Color c, float amount) =>
        new Color(Mathf.Clamp01(c.r + amount), Mathf.Clamp01(c.g + amount), Mathf.Clamp01(c.b + amount), c.a);

    private static Color Darken(Color c, float amount) =>
        new Color(Mathf.Clamp01(c.r - amount), Mathf.Clamp01(c.g - amount), Mathf.Clamp01(c.b - amount), c.a);
}
#endif
