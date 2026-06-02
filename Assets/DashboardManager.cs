using UnityEngine;
using TMPro;
using Firebase.Database;
using Firebase.Auth;
using UnityEngine.SceneManagement;

public class DashboardManager : MonoBehaviour
{
	public TextMeshProUGUI welcomeText;

	void Start()
	{
		// 1. Greet the User
		FirebaseUser currentUser = FirebaseAuth.DefaultInstance.CurrentUser;

		if (currentUser == null)
		{
			if (welcomeText != null)
				welcomeText.text = "Welcome!";
			Debug.LogWarning("DashboardManager: No user is currently logged in.");
			return;
		}

		string userId = currentUser.UserId;

		// Set a loading message while fetching from database
		if (welcomeText != null)
			welcomeText.text = "Loading...";

		FirebaseDatabase.DefaultInstance.RootReference
			.Child("users").Child(userId).GetValueAsync().ContinueWith(task =>
		{
			if (task.IsFaulted)
			{
				Debug.LogError("DashboardManager: Failed to fetch user data: " + task.Exception);
				UnityMainThreadDispatcher.Instance().Enqueue(() =>
				{
					if (welcomeText != null)
						welcomeText.text = "Welcome!";
				});
				return;
			}

			if (task.IsCompleted && task.Result != null && task.Result.Exists)
			{
				string name = "User";
				if (task.Result.Child("Name").Exists)
				{
					name = task.Result.Child("Name").Value.ToString();
				}

				UnityMainThreadDispatcher.Instance().Enqueue(() =>
				{
					if (welcomeText != null)
						welcomeText.text = $"Welcome back, {name}!";
				});
			}
			else
			{
				UnityMainThreadDispatcher.Instance().Enqueue(() =>
				{
					if (welcomeText != null)
						welcomeText.text = "Welcome!";
				});
			}
		});
	}

	// 2. Navigation Logic
	public void JoinClassroom() { SceneManager.LoadScene("ClassroomScene"); }
	public void Logout() { FirebaseAuth.DefaultInstance.SignOut(); SceneManager.LoadScene("AuthScene"); }
}