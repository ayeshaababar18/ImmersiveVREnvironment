using UnityEngine;

public sealed class CardboardVrRuntime : MonoBehaviour
{
    private const float EyeOffset = 0.032f;
    private const float CenterDividerWidth = 6f;

    private Quaternion recenterOffset = Quaternion.identity;
    private Camera leftCamera;
    private Camera rightCamera;

    private void Start()
    {
        Screen.sleepTimeout = SleepTimeout.NeverSleep;
        Screen.orientation = ScreenOrientation.LandscapeLeft;

        Input.gyro.enabled = SystemInfo.supportsGyroscope;
        SetupStereoCameras();
        RecenterView();
    }

    private void Update()
    {
        if (SystemInfo.supportsGyroscope)
        {
            transform.localRotation = recenterOffset * GyroToUnity(Input.gyro.attitude);
        }

        if (Input.touchCount >= 2)
        {
            RecenterView();
        }
    }

    private void SetupStereoCameras()
    {
        leftCamera = GetComponentInChildren<Camera>();
        if (leftCamera == null)
        {
            var cameraObject = new GameObject("Left Eye Camera");
            cameraObject.transform.SetParent(transform, false);
            leftCamera = cameraObject.AddComponent<Camera>();
            cameraObject.AddComponent<AudioListener>();
        }

        leftCamera.name = "Left Eye Camera";
        leftCamera.tag = "MainCamera";
        leftCamera.stereoTargetEye = StereoTargetEyeMask.None;
        leftCamera.rect = new Rect(0f, 0f, 0.5f, 1f);
        leftCamera.transform.localPosition = new Vector3(-EyeOffset, 0f, 0f);
        leftCamera.transform.localRotation = Quaternion.identity;

        var rightObject = new GameObject("Right Eye Camera");
        rightObject.transform.SetParent(transform, false);
        rightCamera = rightObject.AddComponent<Camera>();
        rightCamera.CopyFrom(leftCamera);
        rightCamera.tag = "Untagged";
        rightCamera.stereoTargetEye = StereoTargetEyeMask.None;
        rightCamera.rect = new Rect(0.5f, 0f, 0.5f, 1f);
        rightCamera.transform.localPosition = new Vector3(EyeOffset, 0f, 0f);
        rightCamera.transform.localRotation = Quaternion.identity;
        rightCamera.depth = leftCamera.depth;
    }

    public void RecenterView()
    {
        if (!SystemInfo.supportsGyroscope)
        {
            transform.localRotation = Quaternion.identity;
            return;
        }

        recenterOffset = Quaternion.Inverse(GyroToUnity(Input.gyro.attitude));
    }

    private static Quaternion GyroToUnity(Quaternion q)
    {
        return Quaternion.Euler(90f, 0f, 0f) * new Quaternion(q.x, q.y, -q.z, -q.w);
    }

    private void OnGUI()
    {
        var oldColor = GUI.color;
        GUI.color = Color.black;
        GUI.DrawTexture(
            new Rect((Screen.width - CenterDividerWidth) * 0.5f, 0f, CenterDividerWidth, Screen.height),
            Texture2D.whiteTexture);
        GUI.color = oldColor;
    }
}
