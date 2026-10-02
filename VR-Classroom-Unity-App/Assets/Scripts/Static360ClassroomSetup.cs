using UnityEngine;
using UnityEngine.Rendering;

/// <summary>Static mobile-VR classroom: panoramic room plus fixed 2D student avatars.</summary>
public sealed class Static360ClassroomSetup : MonoBehaviour
{
    public static bool IsStaticScene { get; private set; }
    [RuntimeInitializeOnLoadMethod(RuntimeInitializeLoadType.AfterSceneLoad)]
    private static void Create()
    {
        if (FindObjectOfType<Static360ClassroomSetup>() != null) return;
        new GameObject(nameof(Static360ClassroomSetup)).AddComponent<Static360ClassroomSetup>();
    }

    private void Start()
    {
        IsStaticScene = true;
        Disable3DEnvironment();
        ApplyPanorama();
        if (FindObjectOfType<Static360AvatarManager>() == null)
            new GameObject(nameof(Static360AvatarManager)).AddComponent<Static360AvatarManager>();
    }

    private void Update()
    {
        foreach (var renderer in FindObjectsOfType<Renderer>())
        {
            if (renderer.transform.root.name.StartsWith("VRPlayer-")) renderer.enabled = false;
        }
    }

    private static void Disable3DEnvironment()
    {
        var room = GameObject.Find("Optimized Scaniverse Environment");
        if (room != null) room.SetActive(false);
        var projector = GameObject.Find("ClassroomProjectorScreen");
        if (projector != null) projector.SetActive(false);
        var whiteboard = GameObject.Find("ClassroomWhiteboard");
        if (whiteboard != null) whiteboard.SetActive(false);
    }

    private static void ApplyPanorama()
    {
        var texture = Resources.Load<Texture2D>("Classroom360/360view");
        if (texture == null) { Debug.LogError("[Static360] 360view.jpg was not found in Resources/Classroom360."); return; }
        var shader = Shader.Find("Skybox/Panoramic");
        if (shader == null) { Debug.LogError("[Static360] Skybox/Panoramic shader is unavailable."); return; }
        var material = new Material(shader) { name = "Static Classroom 360 Skybox" };
        material.SetTexture("_Tex", texture);
        material.SetFloat("_Mapping", 1f);
        material.SetFloat("_ImageType", 0f);
        material.SetFloat("_Layout", 0f);
        material.SetFloat("_Exposure", 1f);
        material.SetFloat("_Rotation", 0f);
        RenderSettings.skybox = material;
        RenderSettings.ambientMode = AmbientMode.Skybox;
        RenderSettings.reflectionIntensity = 0f;
        DynamicGI.UpdateEnvironment();
        Debug.Log("[Static360] Panoramic classroom background enabled.");
    }
}

/// <summary>Creates fixed, billboarded 2D avatar cards with no movement/navigation.</summary>
public sealed class Static360AvatarManager : MonoBehaviour
{
    private readonly Vector3[] _seats =
    {
        new Vector3(-5.3f, 1.05f, 4.2f), new Vector3(-3.6f, 1.05f, 4.5f), new Vector3(-1.9f, 1.05f, 4.8f),
        new Vector3(0.0f, 1.05f, 4.8f), new Vector3(1.9f, 1.05f, 4.8f), new Vector3(3.7f, 1.05f, 4.5f),
        new Vector3(-3.8f, 1.1f, 6.2f), new Vector3(-1.3f, 1.1f, 6.4f), new Vector3(1.3f, 1.1f, 6.4f), new Vector3(3.8f, 1.1f, 6.2f)
    };

    private void Start()
    {
        var camera = Camera.main;
        if (camera == null) return;
        var texture = BuildAvatarTexture();
        for (int i = 0; i < _seats.Length; i++) CreateAvatar(i, _seats[i], texture);
    }

    private static Texture2D BuildAvatarTexture()
    {
        const int size = 96;
        var t = new Texture2D(size, size, TextureFormat.RGBA32, false) { name = "StaticAvatarSprite" };
        var clear = new Color(0, 0, 0, 0);
        var pixels = new Color[size * size];
        for (int i = 0; i < pixels.Length; i++) pixels[i] = clear;
        var head = new Color(.96f, .72f, .52f, 1f);
        var body = new Color(.12f, .35f, .72f, 1f);
        for (int y = 18; y < 82; y++) for (int x = 18; x < 78; x++)
        {
            float dx = x - 48f, dy = y - 62f;
            if (dx * dx + dy * dy < 17f * 17f) pixels[y * size + x] = head;
            float bx = x - 48f, by = y - 28f;
            if ((bx * bx) / (27f * 27f) + (by * by) / (24f * 24f) < 1f) pixels[y * size + x] = body;
        }
        t.SetPixels(pixels); t.Apply(false, true); t.wrapMode = TextureWrapMode.Clamp; t.filterMode = FilterMode.Bilinear; return t;
    }

    private static void CreateAvatar(int index, Vector3 position, Texture2D texture)
    {
        var go = GameObject.CreatePrimitive(PrimitiveType.Quad);
        go.name = "StaticStudentAvatar_" + (index + 1).ToString("00");
        go.transform.position = position;
        go.transform.localScale = new Vector3(.72f, .72f, .72f);
        var collider = go.GetComponent<Collider>(); if (collider != null) Destroy(collider);
        var material = new Material(Shader.Find("Unlit/Transparent"));
        material.mainTexture = texture; material.color = Color.white; material.renderQueue = 3000;
        go.GetComponent<Renderer>().material = material;
        var labelGo = new GameObject("StudentLabel"); labelGo.transform.SetParent(go.transform, false); labelGo.transform.localPosition = new Vector3(0f, .58f, 0f);
        var label = labelGo.AddComponent<TextMesh>(); label.text = "Student " + (index + 1).ToString("00"); label.anchor = TextAnchor.MiddleCenter; label.alignment = TextAlignment.Center; label.characterSize = .045f; label.fontSize = 32; label.color = Color.white;
        go.AddComponent<Static360Billboard>();
    }
}

public sealed class Static360Billboard : MonoBehaviour
{
    private void LateUpdate()
    {
        var camera = Camera.main; if (camera == null) return;
        transform.forward = transform.position - camera.transform.position;
    }
}