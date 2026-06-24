using UnityEngine;
using TMPro;

/// <summary>
/// Listens for the Intent sent from the Native Android App.
/// Extracts the ROOM_CODE for Fusion and the AVATAR_ID for the player model.
/// </summary>
public class AndroidIntentReceiver : MonoBehaviour
{
	[Header("UI (Optional for Testing)")]
	public TextMeshProUGUI debugText;

	// Shared variables for the Network Spawner to use
	public static string SharedRoomCode { get; private set; } = "";
	public static int SharedAvatarID { get; private set; } = 0; // Default to avatar 0

	void Start()
	{
		CheckForAndroidIntent();
	}

	private void CheckForAndroidIntent()
	{
		// 1. PC Testing Mock
		if (Application.platform != RuntimePlatform.Android)
		{
			Debug.Log("[Intent Bridge] Running in Editor. Mocking data.");
			SharedRoomCode = "123456";
			SharedAvatarID = 0;
			if (debugText != null) debugText.text = "PC Test - Code: " + SharedRoomCode + " | Avatar: " + SharedAvatarID;
			return;
		}

		// 2. Android Intent Reading
		try
		{
			AndroidJavaClass UnityPlayer = new AndroidJavaClass("com.unity3d.player.UnityPlayer");
			AndroidJavaObject currentActivity = UnityPlayer.GetStatic<AndroidJavaObject>("currentActivity");
			AndroidJavaObject intent = currentActivity.Call<AndroidJavaObject>("getIntent");

			// Extract Room Code
			if (intent.Call<bool>("hasExtra", "ROOM_CODE"))
			{
				SharedRoomCode = intent.Call<string>("getStringExtra", "ROOM_CODE");
			}

			// Extract Avatar ID (Sent as an integer from Android Studio)
			if (intent.Call<bool>("hasExtra", "AVATAR_ID"))
			{
				SharedAvatarID = intent.Call<int>("getIntExtra", "AVATAR_ID", 0);
			}

			Debug.Log($"[Intent Bridge] SUCCESS! Room: {SharedRoomCode} | Avatar ID: {SharedAvatarID}");
			if (debugText != null) debugText.text = $"Room: {SharedRoomCode} | Avatar: {SharedAvatarID}";
		}
		catch (System.Exception e)
		{
			Debug.LogError("[Intent Bridge] Error reading Intent: " + e.Message);
		}
	}
}