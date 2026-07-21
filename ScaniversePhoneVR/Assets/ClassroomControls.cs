using System.Collections;
using UnityEngine;

#if UNITY_ANDROID
using UnityEngine.Android;
#endif

/// <summary>
/// Lightweight classroom controls designed for the project's side-by-side Cardboard renderer.
/// The same controls are drawn in each eye so they converge naturally in a phone headset.
/// </summary>
public sealed class ClassroomControls : MonoBehaviour
{
    private const float ReferenceEyeWidth = 960f;
    private const float ReferenceHeight = 1080f;

    private CardboardVrRuntime vrRuntime;
    private bool microphoneMuted = true;
    private bool handRaised;
    private bool helpVisible;
    private bool exitConfirmationVisible;
    private AudioClip microphoneClip;
    private string microphoneDevice;
    private string statusMessage = "Classroom controls ready";
    private float statusUntil;

    private GUIStyle panelStyle;
    private GUIStyle buttonStyle;
    private GUIStyle activeButtonStyle;
    private GUIStyle titleStyle;
    private GUIStyle bodyStyle;
    private GUIStyle statusStyle;
    private GUIStyle dangerButtonStyle;
    private Texture2D panelTexture;
    private Texture2D buttonTexture;
    private Texture2D activeTexture;
    private Texture2D dangerTexture;

    private void Awake()
    {
        vrRuntime = GetComponent<CardboardVrRuntime>();
        microphoneMuted = PlayerPrefs.GetInt("Classroom.MicrophoneMuted", 1) != 0;
        handRaised = false;
        statusUntil = Time.unscaledTime + 4f;
    }

    private void OnApplicationPause(bool paused)
    {
        if (paused)
        {
            StopMicrophone();
        }
    }

    private void OnDestroy()
    {
        StopMicrophone();
        Destroy(panelTexture);
        Destroy(buttonTexture);
        Destroy(activeTexture);
        Destroy(dangerTexture);
    }

    private void OnGUI()
    {
        EnsureStyles();

        float eyeWidth = Screen.width * 0.5f;
        for (int eye = 0; eye < 2; eye++)
        {
            DrawEyeControls(eye * eyeWidth, eyeWidth, Screen.height);
        }
    }

    private void DrawEyeControls(float eyeX, float eyeWidth, float screenHeight)
    {
        float scale = Mathf.Min(eyeWidth / ReferenceEyeWidth, screenHeight / ReferenceHeight);
        float toolbarWidth = 760f * scale;
        float toolbarHeight = 112f * scale;
        float toolbarX = eyeX + (eyeWidth - toolbarWidth) * 0.5f;
        float toolbarY = screenHeight - toolbarHeight - 54f * scale;
        float padding = 14f * scale;
        float gap = 10f * scale;
        float buttonWidth = (toolbarWidth - padding * 2f - gap * 3f) / 4f;
        float buttonHeight = toolbarHeight - padding * 2f;

        GUI.Box(new Rect(toolbarX, toolbarY, toolbarWidth, toolbarHeight), GUIContent.none, panelStyle);

        var rect = new Rect(toolbarX + padding, toolbarY + padding, buttonWidth, buttonHeight);
        if (GUI.Button(rect, microphoneMuted ? "MIC\nMUTED" : "MIC\nON", microphoneMuted ? buttonStyle : activeButtonStyle))
        {
            ToggleMicrophone();
        }

        rect.x += buttonWidth + gap;
        if (GUI.Button(rect, handRaised ? "LOWER\nHAND" : "RAISE\nHAND", handRaised ? activeButtonStyle : buttonStyle))
        {
            ToggleHand();
        }

        rect.x += buttonWidth + gap;
        if (GUI.Button(rect, "RECENTER", buttonStyle))
        {
            vrRuntime.RecenterView();
            ShowStatus("View recentered");
        }

        rect.x += buttonWidth + gap;
        if (GUI.Button(rect, "OPTIONS", helpVisible ? activeButtonStyle : buttonStyle))
        {
            helpVisible = !helpVisible;
            exitConfirmationVisible = false;
        }

        if (handRaised)
        {
            GUI.Label(
                new Rect(eyeX + (eyeWidth - 470f * scale) * 0.5f, 58f * scale, 470f * scale, 70f * scale),
                "HAND RAISED - WAIT FOR TEACHER",
                activeButtonStyle);
        }

        if (Time.unscaledTime < statusUntil)
        {
            GUI.Label(
                new Rect(eyeX + (eyeWidth - 600f * scale) * 0.5f, toolbarY - 58f * scale, 600f * scale, 42f * scale),
                statusMessage,
                statusStyle);
        }

        if (helpVisible)
        {
            DrawOptions(eyeX, eyeWidth, screenHeight, scale);
        }
    }

    private void DrawOptions(float eyeX, float eyeWidth, float screenHeight, float scale)
    {
        float width = 650f * scale;
        float height = 410f * scale;
        float x = eyeX + (eyeWidth - width) * 0.5f;
        float y = (screenHeight - height) * 0.5f - 35f * scale;
        float pad = 30f * scale;

        GUI.Box(new Rect(x, y, width, height), GUIContent.none, panelStyle);
        GUI.Label(new Rect(x + pad, y + 20f * scale, width - pad * 2f, 54f * scale), "CLASSROOM OPTIONS", titleStyle);
        GUI.Label(
            new Rect(x + pad, y + 82f * scale, width - pad * 2f, 145f * scale),
            "Mute controls this phone's microphone.\nRaise Hand shows your current request locally.\nTap RECENTER or touch with two fingers to reset your view.",
            bodyStyle);

        if (!exitConfirmationVisible)
        {
            if (GUI.Button(new Rect(x + pad, y + 265f * scale, width - pad * 2f, 66f * scale), "EXIT CLASSROOM", dangerButtonStyle))
            {
                exitConfirmationVisible = true;
            }
        }
        else
        {
            GUI.Label(new Rect(x + pad, y + 238f * scale, width - pad * 2f, 42f * scale), "Exit the classroom?", bodyStyle);
            float actionWidth = (width - pad * 2f - 12f * scale) * 0.5f;
            if (GUI.Button(new Rect(x + pad, y + 285f * scale, actionWidth, 62f * scale), "CANCEL", buttonStyle))
            {
                exitConfirmationVisible = false;
            }

            if (GUI.Button(new Rect(x + pad + actionWidth + 12f * scale, y + 285f * scale, actionWidth, 62f * scale), "EXIT", dangerButtonStyle))
            {
                Application.Quit();
            }
        }
    }

    private void ToggleMicrophone()
    {
        if (!microphoneMuted)
        {
            SetMicrophoneMuted(true);
            return;
        }

#if UNITY_ANDROID && !UNITY_EDITOR
        if (!Permission.HasUserAuthorizedPermission(Permission.Microphone))
        {
            StartCoroutine(RequestMicrophonePermission());
            return;
        }
#endif

        StartMicrophone();
    }

#if UNITY_ANDROID && !UNITY_EDITOR
    private IEnumerator RequestMicrophonePermission()
    {
        Permission.RequestUserPermission(Permission.Microphone);
        float timeout = Time.realtimeSinceStartup + 12f;
        while (!Permission.HasUserAuthorizedPermission(Permission.Microphone) && Time.realtimeSinceStartup < timeout)
        {
            yield return null;
        }

        if (Permission.HasUserAuthorizedPermission(Permission.Microphone))
        {
            StartMicrophone();
        }
        else
        {
            SetMicrophoneMuted(true);
            ShowStatus("Microphone permission was not granted");
        }
    }
#else
    private IEnumerator RequestMicrophonePermission()
    {
        yield break;
    }
#endif

    private void StartMicrophone()
    {
        if (Microphone.devices == null || Microphone.devices.Length == 0)
        {
            SetMicrophoneMuted(true);
            ShowStatus("No microphone was found");
            return;
        }

        microphoneDevice = Microphone.devices[0];
        microphoneClip = Microphone.Start(microphoneDevice, true, 1, 16000);
        if (microphoneClip == null)
        {
            SetMicrophoneMuted(true);
            ShowStatus("Microphone could not be started");
            return;
        }

        SetMicrophoneMuted(false);
        ShowStatus("Microphone is on");
    }

    private void StopMicrophone()
    {
        if (!string.IsNullOrEmpty(microphoneDevice) && Microphone.IsRecording(microphoneDevice))
        {
            Microphone.End(microphoneDevice);
        }

        microphoneDevice = null;
        microphoneClip = null;
    }

    private void SetMicrophoneMuted(bool muted)
    {
        microphoneMuted = muted;
        if (muted)
        {
            StopMicrophone();
            ShowStatus("Microphone muted");
        }

        PlayerPrefs.SetInt("Classroom.MicrophoneMuted", muted ? 1 : 0);
        PlayerPrefs.Save();
    }

    private void ToggleHand()
    {
        handRaised = !handRaised;
        ShowStatus(handRaised ? "Your hand is raised" : "Your hand is lowered");
    }

    private void ShowStatus(string message)
    {
        statusMessage = message;
        statusUntil = Time.unscaledTime + 2.5f;
    }

    private void EnsureStyles()
    {
        if (panelStyle != null)
        {
            return;
        }

        panelTexture = CreateTexture(new Color(0.035f, 0.055f, 0.085f, 0.94f));
        buttonTexture = CreateTexture(new Color(0.10f, 0.15f, 0.22f, 0.98f));
        activeTexture = CreateTexture(new Color(0.05f, 0.55f, 0.45f, 0.98f));
        dangerTexture = CreateTexture(new Color(0.72f, 0.16f, 0.19f, 0.98f));

        panelStyle = new GUIStyle(GUI.skin.box) { normal = { background = panelTexture } };
        buttonStyle = CreateButtonStyle(buttonTexture);
        activeButtonStyle = CreateButtonStyle(activeTexture);
        dangerButtonStyle = CreateButtonStyle(dangerTexture);
        titleStyle = new GUIStyle(GUI.skin.label)
        {
            alignment = TextAnchor.MiddleCenter,
            fontSize = 30,
            fontStyle = FontStyle.Bold,
            normal = { textColor = Color.white }
        };
        bodyStyle = new GUIStyle(GUI.skin.label)
        {
            alignment = TextAnchor.UpperCenter,
            fontSize = 23,
            wordWrap = true,
            normal = { textColor = new Color(0.88f, 0.92f, 0.97f) }
        };
        statusStyle = new GUIStyle(bodyStyle)
        {
            alignment = TextAnchor.MiddleCenter,
            fontSize = 22,
            fontStyle = FontStyle.Bold
        };
    }

    private static GUIStyle CreateButtonStyle(Texture2D background)
    {
        return new GUIStyle(GUI.skin.button)
        {
            alignment = TextAnchor.MiddleCenter,
            fontSize = 22,
            fontStyle = FontStyle.Bold,
            wordWrap = true,
            normal = { background = background, textColor = Color.white },
            hover = { background = background, textColor = Color.white },
            active = { background = background, textColor = Color.white }
        };
    }

    private static Texture2D CreateTexture(Color color)
    {
        var texture = new Texture2D(1, 1, TextureFormat.RGBA32, false);
        texture.SetPixel(0, 0, color);
        texture.Apply();
        return texture;
    }
}
