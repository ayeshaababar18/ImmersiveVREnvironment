using UnityEngine;
using TMPro;

/// <summary>
/// Listens for the Intent sent from the Native Android App.
/// Extracts the ROOM_CODE for Fusion and the AVATAR_ID for the player model.
/// </summary>
public class AndroidIntentReceiver : MonoBehaviour
{
	public const string ExtraRoomCode = "ROOM_CODE";
	public const string ExtraUserId = "USER_ID";
	public const string ExtraUserRole = "USER_ROLE";
	public const string ExtraIsTeacher = "IS_TEACHER";
	public const string ExtraConnectedTeacher = "CONNECTED_TEACHER";
	public const string ExtraAvatarId = "AVATAR_ID";
	public const string ExtraFirebaseCustomToken = "FIREBASE_CUSTOM_TOKEN";

	[Header("UI (Optional for Testing)")]
	public TextMeshProUGUI debugText;

	// Shared variables for the Network Spawner to use
	public static string SharedRoomCode { get; private set; } = "";
	public static string SharedUserId { get; private set; } = "";
	public static string SharedUserRole { get; private set; } = "";
	public static string SharedConnectedTeacher { get; private set; } = "";
	public static bool SharedIsTeacher { get; private set; } = false;
	public static string SharedAvatarString { get; private set; } = "Avatar Alpha"; // Default to Avatar Alpha
	public static string SharedFirebaseCustomToken { get; private set; } = "";

	void Start()
	{
		ReadIntent();
		UpdateDebugText();
	}

	public static void ReadIntent()
	{
		// 1. PC Testing Mock
		if (Application.platform != RuntimePlatform.Android)
		{
			Debug.Log("[Intent Bridge] Running in Editor. Mocking data.");
			SharedRoomCode = "123456";
			SharedUserRole = "student";
			SharedIsTeacher = false;
			SharedAvatarString = "Avatar Alpha";
			return;
		}

		// 2. Android Intent Reading
		try
		{
			AndroidJavaClass UnityPlayer = new AndroidJavaClass("com.unity3d.player.UnityPlayer");
			AndroidJavaObject currentActivity = UnityPlayer.GetStatic<AndroidJavaObject>("currentActivity");
			AndroidJavaObject intent = currentActivity.Call<AndroidJavaObject>("getIntent");

			// Extract Room Code
			if (intent.Call<bool>("hasExtra", ExtraRoomCode))
			{
				SharedRoomCode = intent.Call<string>("getStringExtra", ExtraRoomCode);
			}

			if (intent.Call<bool>("hasExtra", ExtraUserId))
			{
				SharedUserId = intent.Call<string>("getStringExtra", ExtraUserId);
			}

			if (intent.Call<bool>("hasExtra", ExtraUserRole))
			{
				SharedUserRole = intent.Call<string>("getStringExtra", ExtraUserRole);
			}

			if (intent.Call<bool>("hasExtra", ExtraIsTeacher))
			{
				SharedIsTeacher = intent.Call<bool>("getBooleanExtra", ExtraIsTeacher, false);
			}
			else
			{
				SharedIsTeacher = string.Equals(SharedUserRole, "teacher", System.StringComparison.OrdinalIgnoreCase);
			}

			if (intent.Call<bool>("hasExtra", ExtraConnectedTeacher))
			{
				SharedConnectedTeacher = intent.Call<string>("getStringExtra", ExtraConnectedTeacher);
			}

			// Extract Avatar ID (Sent as a string from Android Studio)
			if (intent.Call<bool>("hasExtra", ExtraAvatarId))
			{
				SharedAvatarString = intent.Call<string>("getStringExtra", ExtraAvatarId);
			}

			if (intent.Call<bool>("hasExtra", ExtraFirebaseCustomToken))
			{
				SharedFirebaseCustomToken = intent.Call<string>("getStringExtra", ExtraFirebaseCustomToken);
			}

			Debug.Log($"[Intent Bridge] SUCCESS! Room: {SharedRoomCode} | Role: {SharedUserRole} | Teacher: {SharedIsTeacher} | User: {SharedUserId} | Avatar ID: {SharedAvatarString}");
		}
		catch (System.Exception e)
		{
			Debug.LogError("[Intent Bridge] Error reading Intent: " + e.Message);
		}
	}

	public static void ClearFirebaseCustomToken()
	{
		SharedFirebaseCustomToken = "";
	}

	private void UpdateDebugText()
	{
		if (debugText == null)
		{
			return;
		}

		debugText.text = $"Room: {SharedRoomCode} | Role: {SharedUserRole} | Avatar: {SharedAvatarString}";
	}
}
