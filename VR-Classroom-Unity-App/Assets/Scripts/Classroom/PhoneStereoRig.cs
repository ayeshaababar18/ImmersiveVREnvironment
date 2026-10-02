using UnityEngine;
using UnityEngine.XR;

/// <summary>Provides a simple side-by-side stereoscopic view on phones without an XR loader.</summary>
[DefaultExecutionOrder(11000)]
public sealed class PhoneStereoRig : MonoBehaviour
{
    private const float EyeSeparation = 0.064f;
    private Camera _rightEye;
    private bool _configured;

    [RuntimeInitializeOnLoadMethod(RuntimeInitializeLoadType.AfterSceneLoad)]
    private static void Create()
    {
        if (FindObjectOfType<PhoneStereoRig>() != null) return;
        var go = new GameObject(nameof(PhoneStereoRig));
        go.AddComponent<PhoneStereoRig>();
    }

    private void Start()
    {
        ConfigureWhenCameraRigIsReady();
    }

    private void Update()
    {
        if (!_configured)
        {
            ConfigureWhenCameraRigIsReady();
        }
        else
        {
            // Classroom360RuntimeSetup normalizes the main camera rect in LateUpdate.
            // Reassert both eye viewports so the images cannot overlap.
            ApplyEyeViewports(Camera.main);
        }
    }

    private void LateUpdate()
    {
        if (_configured) ApplyEyeViewports(Camera.main);
    }

    private void ConfigureWhenCameraRigIsReady()
    {
        var leftEye = Camera.main;
        if (leftEye == null || XRSettings.enabled || leftEye.rect.width < 0.99f) return;
        if (leftEye.transform.parent == null) return;

        leftEye.rect = new Rect(0f, 0f, 0.5f, 1f);
        leftEye.transform.position -= leftEye.transform.right * (EyeSeparation * 0.5f);

        var rightGo = new GameObject("Right Eye Camera");
        rightGo.transform.SetParent(leftEye.transform.parent, true);
        rightGo.transform.position = leftEye.transform.position + leftEye.transform.right * EyeSeparation;
        rightGo.transform.rotation = leftEye.transform.rotation;
        _rightEye = rightGo.AddComponent<Camera>();
        _rightEye.CopyFrom(leftEye);
        _rightEye.rect = new Rect(0.5f, 0f, 0.5f, 1f);
        _rightEye.depth = leftEye.depth + 0.01f;
        _rightEye.stereoTargetEye = StereoTargetEyeMask.None;
        var listener = rightGo.GetComponent<AudioListener>();
        if (listener != null) listener.enabled = false;

        _configured = true;
        Debug.Log("[PhoneStereoRig] Side-by-side stereoscopic view enabled after camera-rig initialization.");
    }

    private void ApplyEyeViewports(Camera leftEye)
    {
        if (leftEye == null || _rightEye == null) return;
        leftEye.rect = new Rect(0f, 0f, 0.5f, 1f);
        _rightEye.rect = new Rect(0.5f, 0f, 0.5f, 1f);
    }

    private void OnDestroy()
    {
        if (_rightEye != null) Destroy(_rightEye.gameObject);
    }
}