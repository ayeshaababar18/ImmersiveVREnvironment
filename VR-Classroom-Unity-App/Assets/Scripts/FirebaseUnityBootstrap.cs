using System;
using UnityEngine;

/// <summary>
/// Starts the Spark-compatible REST database bridge before any classroom
/// component attaches its listeners. The native Android app remains the only
/// Firebase sign-in surface.
/// </summary>
public sealed class FirebaseUnityBootstrap : MonoBehaviour
{
    private static FirebaseUnityBootstrap _instance;
    private static event Action ReadyHandlers;
    private static bool _isReady;
    private static bool _hasFailed;
    private static string _failureMessage = "";

    public static bool IsReady => _isReady;
    public static bool HasFailed => _hasFailed;
    public static string FailureMessage => _failureMessage;

    [RuntimeInitializeOnLoadMethod(RuntimeInitializeLoadType.BeforeSceneLoad)]
    private static void Create()
    {
        if (_instance != null) return;
        var bootstrap = new GameObject(nameof(FirebaseUnityBootstrap));
        _instance = bootstrap.AddComponent<FirebaseUnityBootstrap>();
        DontDestroyOnLoad(bootstrap);
    }

    public static void RunWhenReady(Action action)
    {
        if (action == null) return;
        if (_isReady)
        {
            action();
            return;
        }

        if (_hasFailed)
        {
            Debug.LogError("[FirebaseBootstrap] Classroom service unavailable: " + _failureMessage);
            return;
        }

        ReadyHandlers += action;
    }

    private void Start()
    {
        AndroidIntentReceiver.ReadIntent();

#if UNITY_EDITOR
        Debug.LogWarning("[FirebaseBootstrap] Editor session: secure Android token handoff is bypassed.");
        MarkReady();
        return;
#endif

        string expectedUid = AndroidIntentReceiver.SharedUserId;

        string idToken = AndroidIntentReceiver.SharedFirebaseIdToken;
        if (string.IsNullOrEmpty(idToken) || string.IsNullOrEmpty(expectedUid) ||
            string.IsNullOrEmpty(AndroidIntentReceiver.SharedRoomCode))
        {
            Fail("Secure classroom data was not supplied. Open VR from the signed-in Android classroom app.");
            return;
        }

        FirebaseRestDatabase.Initialize(idToken);
        FirebaseRestDatabase.Instance.Get("sessions/" + AndroidIntentReceiver.SharedRoomCode,
            (value, error) =>
            {
                if (!string.IsNullOrEmpty(error))
                {
                    Fail("The classroom could not be opened: " + error);
                    return;
                }
                AndroidIntentReceiver.ClearFirebaseIdToken();
                MarkReady();
            });
    }

    private static void MarkReady()
    {
        if (_isReady) return;
        _isReady = true;
        Action handlers = ReadyHandlers;
        ReadyHandlers = null;
        handlers?.Invoke();
    }

    private static void Fail(string message)
    {
        _hasFailed = true;
        _failureMessage = message;
        ReadyHandlers = null;
        Debug.LogError("[FirebaseBootstrap] " + message);
    }
}
