using UnityEngine;
using System;

/// <summary>
/// This script intercepts an Android Intent on startup to extract ROOM_CODE and USER_ID.
/// It uses a Singleton pattern and public static variables so other scripts (like Photon Fusion) 
/// can easily access the retrieved values.
/// </summary>
public class AndroidIntentReceiver : MonoBehaviour
{
    // Singleton instance
    public static AndroidIntentReceiver Instance { get; private set; }

    // Public static properties to store the extracted values
    public static string RoomCode { get; private set; } = string.Empty;
    public static string UserId { get; private set; } = string.Empty;

    private void Awake()
    {
        // Enforce Singleton pattern and keep it alive across scene loads
        if (Instance == null)
        {
            Instance = this;
            DontDestroyOnLoad(gameObject);
        }
        else
        {
            Destroy(gameObject);
            return;
        }

        // Process the Intent when the game starts
        ProcessIntent();
    }

    private void ProcessIntent()
    {
        // 1. Ensure this code only runs on Android to prevent crashes in the Unity Editor
        if (Application.platform == RuntimePlatform.Android)
        {
            try
            {
                // 2. Access the current UnityPlayer activity
                using (AndroidJavaClass unityPlayer = new AndroidJavaClass("com.unity3d.player.UnityPlayer"))
                {
                    using (AndroidJavaObject currentActivity = unityPlayer.GetStatic<AndroidJavaObject>("currentActivity"))
                    {
                        // 3. Get the Intent that launched this activity
                        using (AndroidJavaObject intent = currentActivity.Call<AndroidJavaObject>("getIntent"))
                        {
                            if (intent != null)
                            {
                                // 4. Read the String Extras passed from the Android app
                                string roomCodeExtra = intent.Call<string>("getStringExtra", "ROOM_CODE");
                                string userIdExtra = intent.Call<string>("getStringExtra", "USER_ID");

                                // 5. Null checks and assignments
                                if (!string.IsNullOrEmpty(roomCodeExtra))
                                {
                                    RoomCode = roomCodeExtra;
                                    Debug.Log("[AndroidIntentReceiver] Successfully retrieved ROOM_CODE: " + RoomCode);
                                }
                                else
                                {
                                    Debug.LogWarning("[AndroidIntentReceiver] ROOM_CODE extra is empty or not found.");
                                }

                                if (!string.IsNullOrEmpty(userIdExtra))
                                {
                                    UserId = userIdExtra;
                                    Debug.Log("[AndroidIntentReceiver] Successfully retrieved USER_ID: " + UserId);
                                }
                                else
                                {
                                    Debug.LogWarning("[AndroidIntentReceiver] USER_ID extra is empty or not found.");
                                }
                            }
                            else
                            {
                                Debug.LogError("[AndroidIntentReceiver] Intent is null.");
                            }
                        }
                    }
                }
            }
            catch (Exception e)
            {
                // 6. Handle any JNI/Java exceptions to prevent Unity from crashing
                Debug.LogError("[AndroidIntentReceiver] Error reading Android Intent: " + e.Message);
            }
        }
        else
        {
            // 7. Fallback behavior for Unity Editor
            Debug.Log("[AndroidIntentReceiver] Not running on Android. Intent reading skipped.");
            
            // NOTE: You can assign test values here for when you test in the Unity Editor
            RoomCode = "EDITOR_TEST_ROOM";
            UserId = "EDITOR_TEST_USER";
        }
    }
}
