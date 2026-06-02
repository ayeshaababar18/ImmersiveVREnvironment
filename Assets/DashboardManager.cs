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
		string userId = FirebaseAuth.DefaultInstance.CurrentUser.UserId;
		FirebaseDatabase.DefaultInstance.RootReference.Child("users").Child(userId).GetValueAsync().ContinueWith(task => {
			if (task.IsCompleted)
			{
				string name = task.Result.Child("Name").Value.ToString();
				UnityMainThreadDispatcher.Instance().Enqueue(() => {
					welcomeText.text = $"Welcome back, {name}!";
				});
			}
		});
	}

	// 2. Navigation Logic
	public void JoinClassroom() { SceneManager.LoadScene("ClassroomScene"); }
	public void Logout() { FirebaseAuth.DefaultInstance.SignOut(); SceneManager.LoadScene("LoginScene"); }
}