using System.Collections.Generic;
using UnityEngine;
using UnityEngine.XR;

public sealed class Classroom360RuntimeSetup : MonoBehaviour
{
    private static bool _created;
    private Camera _camera;
    private bool _useGyroFallback;
    private Quaternion _gyroCorrection = Quaternion.Euler(90f, 0f, 0f);

    [RuntimeInitializeOnLoadMethod(RuntimeInitializeLoadType.AfterSceneLoad)]
    private static void Create()
    {
        if (_created)
        {
            return;
        }

        _created = true;
        var host = new GameObject(nameof(Classroom360RuntimeSetup));
        DontDestroyOnLoad(host);
        host.AddComponent<Classroom360RuntimeSetup>();
    }

    private void Awake()
    {
        Screen.orientation = ScreenOrientation.LandscapeLeft;
        Screen.autorotateToLandscapeLeft = true;
        Screen.autorotateToLandscapeRight = true;
        Screen.autorotateToPortrait = false;
        Screen.autorotateToPortraitUpsideDown = false;
        Application.targetFrameRate = 60;

        if (SystemInfo.supportsGyroscope)
        {
            Input.gyro.enabled = true;
        }
    }

    private void LateUpdate()
    {
        EnsureCamera();
        EnsureSkybox();

        _useGyroFallback = !IsXRRunning() && SystemInfo.supportsGyroscope;
        if (_useGyroFallback && _camera != null)
        {
            _camera.transform.localRotation = _gyroCorrection * Input.gyro.attitude;
        }
    }

    private void EnsureCamera()
    {
        if (_camera == null)
        {
            _camera = Camera.main;
            if (_camera == null)
            {
                _camera = FindObjectOfType<Camera>();
            }
        }

        if (_camera == null)
        {
            return;
        }

        _camera.clearFlags = CameraClearFlags.Skybox;
        _camera.nearClipPlane = 0.03f;
        _camera.farClipPlane = 1000f;
        _camera.fieldOfView = 75f;
    }

    private void EnsureSkybox()
    {
        if (RenderSettings.skybox == null)
        {
            return;
        }

        RenderSettings.skybox.SetFloat("_Mapping", 1f);
        RenderSettings.skybox.SetFloat("_ImageType", 0f);
        RenderSettings.skybox.SetFloat("_Layout", 0f);
        RenderSettings.skybox.SetFloat("_Exposure", 1f);
    }

    private static bool IsXRRunning()
    {
        var displays = new List<XRDisplaySubsystem>();
        SubsystemManager.GetInstances(displays);
        foreach (var display in displays)
        {
            if (display != null && display.running)
            {
                return true;
            }
        }

        return false;
    }
}
