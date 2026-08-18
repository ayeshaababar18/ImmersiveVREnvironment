using System;
using Firebase;
using Firebase.Auth;
using Firebase.Extensions;
using UnityEngine;

/// <summary>
/// Authenticates the separately installed Unity application as the Android user
/// before any classroom component attaches Firebase listeners.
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

        FirebaseApp.CheckAndFixDependenciesAsync().ContinueWithOnMainThread(task =>
        {
            if (task.IsFaulted || task.IsCanceled || task.Result != DependencyStatus.Available)
            {
                Fail("Firebase dependencies are unavailable.");
                return;
            }

            AuthenticateUnity();
        });
    }

    private static void AuthenticateUnity()
    {
        FirebaseAuth auth = FirebaseAuth.DefaultInstance;
        string expectedUid = AndroidIntentReceiver.SharedUserId;

        if (auth.CurrentUser != null &&
            (string.IsNullOrEmpty(expectedUid) || auth.CurrentUser.UserId == expectedUid))
        {
            MarkReady();
            return;
        }

        string customToken = AndroidIntentReceiver.SharedFirebaseCustomToken;
        if (string.IsNullOrEmpty(customToken) || string.IsNullOrEmpty(expectedUid))
        {
            Fail("Secure login data was not supplied. Open VR from the signed-in Android classroom app.");
            return;
        }

        if (auth.CurrentUser != null)
        {
            auth.SignOut();
        }

        auth.SignInWithCustomTokenAsync(customToken).ContinueWithOnMainThread(task =>
        {
            AndroidIntentReceiver.ClearFirebaseCustomToken();
            if (task.IsFaulted || task.IsCanceled || task.Result == null || task.Result.User == null)
            {
                Fail("Firebase rejected the Unity login token.");
                return;
            }

            if (task.Result.User.UserId != expectedUid)
            {
                auth.SignOut();
                Fail("Unity login did not match the Android account.");
                return;
            }

            Debug.Log("[FirebaseBootstrap] Unity authenticated for the Android classroom user.");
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
