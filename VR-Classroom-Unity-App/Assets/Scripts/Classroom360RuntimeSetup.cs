using System.Collections.Generic;
using UnityEngine;
#if ENABLE_INPUT_SYSTEM
using UnityEngine.InputSystem;
#endif
using UnityEngine.XR;

[DefaultExecutionOrder(10000)]
public sealed class Classroom360RuntimeSetup : MonoBehaviour
{
    private static bool _created;
    private Camera _camera;
    private Transform _cameraRig;
    private NativeAndroidRotationProvider _nativeRotationProvider;
    private bool _hasNativeStartRotation;
    private float _nextFullscreenRefreshTime;
    private Quaternion _nativeStartRotation = Quaternion.identity;
    private Quaternion _startInputSystemAttitude = Quaternion.identity;
    private const float PitchFromNativeYaw = -1f;
    private const float YawFromNativePitch = 1f;
    private const float RollFromNativeRoll = -1f;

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
        Screen.fullScreen = true;
        Screen.sleepTimeout = SleepTimeout.NeverSleep;
        Screen.orientation = ScreenOrientation.LandscapeLeft;
        Screen.autorotateToLandscapeLeft = true;
        Screen.autorotateToLandscapeRight = true;
        Screen.autorotateToPortrait = false;
        Screen.autorotateToPortraitUpsideDown = false;
        Application.targetFrameRate = 60;
        QualitySettings.vSyncCount = 0;

        _nativeRotationProvider = new NativeAndroidRotationProvider();
        _nativeRotationProvider.Start();

#if ENABLE_INPUT_SYSTEM
        if (AttitudeSensor.current != null)
        {
            InputSystem.EnableDevice(AttitudeSensor.current);
            _startInputSystemAttitude = InputSystemAttitudeToUnity(AttitudeSensor.current.attitude.ReadValue());
        }

        if (UnityEngine.InputSystem.Gyroscope.current != null)
        {
            InputSystem.EnableDevice(UnityEngine.InputSystem.Gyroscope.current);
        }

        if (Accelerometer.current != null)
        {
            InputSystem.EnableDevice(Accelerometer.current);
        }
#endif
    }

    private void OnEnable()
    {
        Application.onBeforeRender += ApplyPhoneRotation;
    }

    private void OnDisable()
    {
        Application.onBeforeRender -= ApplyPhoneRotation;
        _nativeRotationProvider?.Stop();
    }

    private void Update()
    {
        if (Time.unscaledTime >= _nextFullscreenRefreshTime)
        {
            _nextFullscreenRefreshTime = Time.unscaledTime + 2f;
            ForceImmersiveFullscreen();
        }

    }

    private void LateUpdate()
    {
        EnsureCamera();
        EnsureSceneGeometry();
        EnsureSkybox();

        ApplyPhoneRotation();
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

        EnsureCameraRig();
        _camera.clearFlags = RenderSettings.skybox != null ? CameraClearFlags.Skybox : CameraClearFlags.SolidColor;
        _camera.backgroundColor = new Color(0.035f, 0.055f, 0.09f, 1f);
        _camera.nearClipPlane = 0.03f;
        _camera.farClipPlane = 1000f;
        _camera.fieldOfView = 75f;
        _camera.rect = new Rect(0f, 0f, 1f, 1f);
        _camera.stereoTargetEye = StereoTargetEyeMask.Both;

    }

    private void EnsureCameraRig()
    {
        if (_camera == null || _cameraRig != null)
        {
            return;
        }

        var rig = new GameObject("Classroom360CameraRig");
        _cameraRig = rig.transform;
        // The imported scan bounds are centered near (-0.93, 1.54, -0.07).
        _cameraRig.position = new Vector3(-0.93f, 1.54f, -0.07f);
        _cameraRig.rotation = Quaternion.identity;

        _camera.transform.SetParent(_cameraRig, false);
        _camera.transform.localPosition = Vector3.zero;
        _camera.transform.localRotation = Quaternion.identity;

        Debug.Log("[Classroom360] Camera rig created. Rotation is applied to rig, not directly to XR camera.");
    }

    private bool _geometryConfigured;

    private void EnsureSceneGeometry()
    {
        if (_geometryConfigured) return;
        var environment = GameObject.Find("Optimized Scaniverse Environment");
        if (environment == null) return;

        int rendererCount = 0;
        foreach (var renderer in environment.GetComponentsInChildren<Renderer>(true))
        {
            renderer.enabled = true;
            rendererCount++;
            foreach (var material in renderer.materials)
            {
                // The scan is viewed from inside. Double-sided rendering keeps
                // the classroom walls/furniture visible on mobile GPUs.
                if (material != null && material.HasProperty("_Cull")) material.SetInt("_Cull", 0);
            }
        }

        _geometryConfigured = rendererCount > 0;
        if (_geometryConfigured) Debug.Log("[Classroom360] Classroom scan geometry enabled with double-sided materials.");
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

    private static Quaternion InputSystemAttitudeToUnity(Quaternion attitude)
    {
        return new Quaternion(attitude.x, attitude.y, -attitude.z, -attitude.w);
    }

    private void ApplyPhoneRotation()
    {
        if (_camera == null)
        {
            return;
        }

        if (_nativeRotationProvider != null &&
            _nativeRotationProvider.TryGetRotation(out var nativeRotation))
        {
            if (!_hasNativeStartRotation)
            {
                _nativeStartRotation = nativeRotation;
                _hasNativeStartRotation = true;
            }

            var nativeRelativeRotation = Quaternion.Inverse(_nativeStartRotation) * nativeRotation;
            ApplyRigRotation(RemapLandscapePhoneRotation(nativeRelativeRotation), "native-android");
            return;
        }

#if ENABLE_INPUT_SYSTEM
        if (AttitudeSensor.current != null)
        {
            var attitude = InputSystemAttitudeToUnity(AttitudeSensor.current.attitude.ReadValue());
            var inputSystemRotation = Quaternion.Inverse(_startInputSystemAttitude) * attitude;
            if (!IsNearlyIdentity(inputSystemRotation))
            {
                ApplyRigRotation(RemapLandscapePhoneRotation(inputSystemRotation), "input-system");
                return;
            }
        }
#endif

        var xrRotation = InputTracking.GetLocalRotation(XRNode.CenterEye);
        if (!IsNearlyIdentity(xrRotation))
        {
            ApplyRigRotation(xrRotation, "xr");
            return;
        }

        ApplyRigRotation(Quaternion.identity, "waiting-for-sensor");
    }

    private void ApplyRigRotation(Quaternion rotation, string source)
    {
        if (_cameraRig == null)
        {
            return;
        }

        _cameraRig.localRotation = rotation;

        if (Time.frameCount % 120 == 0)
        {
            Debug.Log($"[Classroom360] Rotation source: {source}, angle: {Quaternion.Angle(rotation, Quaternion.identity):F1}");
        }
    }

    private static Quaternion RemapLandscapePhoneRotation(Quaternion phoneRelativeRotation)
    {
        var euler = ToSignedEuler(phoneRelativeRotation.eulerAngles);

        return Quaternion.Euler(
            euler.y * PitchFromNativeYaw,
            euler.x * YawFromNativePitch,
            euler.z * RollFromNativeRoll);
    }

    private static Vector3 ToSignedEuler(Vector3 euler)
    {
        return new Vector3(
            ToSignedAngle(euler.x),
            ToSignedAngle(euler.y),
            ToSignedAngle(euler.z));
    }

    private static float ToSignedAngle(float angle)
    {
        return angle > 180f ? angle - 360f : angle;
    }

    private static bool IsNearlyIdentity(Quaternion rotation)
    {
        return Quaternion.Angle(rotation, Quaternion.identity) < 0.1f;
    }

    private static bool IsXRInitialized()
    {
        var displays = new List<XRDisplaySubsystem>();
        SubsystemManager.GetInstances(displays);
        foreach (var display in displays)
        {
            if (display != null)
            {
                return true;
            }
        }

        return false;
    }

    private static void ForceImmersiveFullscreen()
    {
#if UNITY_ANDROID && !UNITY_EDITOR
        using (var unityPlayer = new AndroidJavaClass("com.unity3d.player.UnityPlayer"))
        using (var activity = unityPlayer.GetStatic<AndroidJavaObject>("currentActivity"))
        {
            activity.Call("runOnUiThread", new AndroidUiRunnable(() =>
            {
                using (var window = activity.Call<AndroidJavaObject>("getWindow"))
                using (var decorView = window.Call<AndroidJavaObject>("getDecorView"))
                {
                    const int systemUiFlagFullscreen = 0x00000004;
                    const int systemUiFlagHideNavigation = 0x00000002;
                    const int systemUiFlagImmersiveSticky = 0x00001000;
                    const int systemUiFlagLayoutFullscreen = 0x00000400;
                    const int systemUiFlagLayoutHideNavigation = 0x00000200;
                    const int systemUiFlagLayoutStable = 0x00000100;

                    decorView.Call(
                        "setSystemUiVisibility",
                        systemUiFlagFullscreen
                        | systemUiFlagHideNavigation
                        | systemUiFlagImmersiveSticky
                        | systemUiFlagLayoutFullscreen
                        | systemUiFlagLayoutHideNavigation
                        | systemUiFlagLayoutStable);
                }
            }));
        }
#endif
    }

    private sealed class AndroidUiRunnable : AndroidJavaProxy
    {
        private readonly System.Action _action;

        public AndroidUiRunnable(System.Action action)
            : base("java.lang.Runnable")
        {
            _action = action;
        }

        public void run()
        {
            _action?.Invoke();
        }
    }

    private sealed class NativeAndroidRotationProvider
    {
        private readonly object _lock = new object();
        private AndroidJavaObject _sensorManager;
        private AndroidJavaObject _rotationSensor;
        private RotationVectorListener _listener;
        private Quaternion _rotation = Quaternion.identity;
        private bool _hasRotation;

        public void Start()
        {
#if UNITY_ANDROID && !UNITY_EDITOR
            using (var unityPlayer = new AndroidJavaClass("com.unity3d.player.UnityPlayer"))
            using (var activity = unityPlayer.GetStatic<AndroidJavaObject>("currentActivity"))
            {
                _sensorManager = activity.Call<AndroidJavaObject>("getSystemService", "sensor");
            }

            if (_sensorManager == null)
            {
                Debug.LogWarning("[Classroom360] Android SensorManager unavailable.");
                return;
            }

            const int typeGameRotationVector = 15;
            const int typeRotationVector = 11;
            const int sensorDelayGame = 1;

            _rotationSensor = _sensorManager.Call<AndroidJavaObject>(
                "getDefaultSensor",
                typeGameRotationVector);

            if (_rotationSensor == null)
            {
                _rotationSensor = _sensorManager.Call<AndroidJavaObject>(
                    "getDefaultSensor",
                    typeRotationVector);
            }

            if (_rotationSensor == null)
            {
                Debug.LogWarning("[Classroom360] Android rotation-vector sensor not available.");
                return;
            }

            _listener = new RotationVectorListener(this);
            _sensorManager.Call<bool>(
                "registerListener",
                _listener,
                _rotationSensor,
                sensorDelayGame);
            Debug.Log("[Classroom360] Android native rotation-vector sensor listener registered.");
#endif
        }

        public void Stop()
        {
#if UNITY_ANDROID && !UNITY_EDITOR
            if (_sensorManager != null && _listener != null)
            {
                _sensorManager.Call("unregisterListener", _listener);
            }
#endif

            _listener = null;
            _rotationSensor = null;
            _sensorManager = null;
        }

        public bool TryGetRotation(out Quaternion rotation)
        {
            lock (_lock)
            {
                rotation = _rotation;
                return _hasRotation;
            }
        }

        private void SetRotation(float[] values)
        {
            if (values == null || values.Length < 3)
            {
                return;
            }

            var x = values[0];
            var y = values[1];
            var z = values[2];
            var w = values.Length >= 4
                ? values[3]
                : Mathf.Sqrt(Mathf.Max(0f, 1f - x * x - y * y - z * z));

            var androidRotation = new Quaternion(x, y, z, w);
            androidRotation.Normalize();
            var unityRotation = new Quaternion(
                androidRotation.x,
                androidRotation.y,
                -androidRotation.z,
                -androidRotation.w);

            lock (_lock)
            {
                _rotation = unityRotation;
                if (!_hasRotation)
                {
                    Debug.Log("[Classroom360] First Android native rotation-vector event received.");
                }
                _hasRotation = true;
            }
        }

        private sealed class RotationVectorListener : AndroidJavaProxy
        {
            private readonly NativeAndroidRotationProvider _provider;

            public RotationVectorListener(NativeAndroidRotationProvider provider)
                : base("android.hardware.SensorEventListener")
            {
                _provider = provider;
            }

            public void onSensorChanged(AndroidJavaObject sensorEvent)
            {
                _provider.SetRotation(sensorEvent.Get<float[]>("values"));
            }

            public void onAccuracyChanged(AndroidJavaObject sensor, int accuracy)
            {
            }
        }
    }
}
