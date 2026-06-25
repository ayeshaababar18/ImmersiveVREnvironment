using Google.XR.Cardboard;
using UnityEngine;

public sealed class CardboardVrRuntime : MonoBehaviour
{
    private Rect _lastSafeArea;
    private ScreenOrientation _lastOrientation;

    private void Start()
    {
        Screen.sleepTimeout = SleepTimeout.NeverSleep;
        Screen.orientation = ScreenOrientation.LandscapeLeft;
        _lastSafeArea = Screen.safeArea;
        _lastOrientation = Screen.orientation;
        Api.UpdateScreenParams();
    }

    private void Update()
    {
        if (Api.IsCloseButtonPressed)
        {
            Application.Quit();
        }

        if (Api.IsGearButtonPressed)
        {
            Api.ScanDeviceParams();
        }

        if (Api.IsTriggerHeldPressed)
        {
            Api.Recenter();
        }

        if (_lastSafeArea != Screen.safeArea || _lastOrientation != Screen.orientation)
        {
            _lastSafeArea = Screen.safeArea;
            _lastOrientation = Screen.orientation;
            Api.UpdateScreenParams();
        }
    }
}
