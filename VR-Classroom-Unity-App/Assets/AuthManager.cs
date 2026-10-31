using System.Collections;
using System.Collections.Generic;
using System.Text.RegularExpressions;
using UnityEngine;
using TMPro;
using Firebase.Auth;
using Firebase.Database;

public class AuthManager : MonoBehaviour
{
	[Header("Login UI")]
	public TMP_InputField emailLoginField;
	public TMP_InputField passwordLoginField;

	[Header("Registration UI")]
	public TMP_InputField nameRegisterField;
	public TMP_InputField emailRegisterField;
	public TMP_InputField passwordRegisterField;
	public TMP_Dropdown roleRegisterDropdown;

	[Header("UI Feedback")]
	public GameObject toastPanel;
	public TextMeshProUGUI toastText;

	[Header("Panels")]
	public UIFader loginPanel;
	public UIFader registerPanel;

	private FirebaseAuth auth;
	private DatabaseReference dbReference;

	private static readonly Regex EmailRegex = new Regex(
		@"^[a-zA-Z0-9](?:[a-zA-Z0-9._%+\-]*[a-zA-Z0-9])?@(?:[a-zA-Z0-9](?:[a-zA-Z0-9\-]*[a-zA-Z0-9])?\.)+[a-zA-Z]{2,}$",
		RegexOptions.Compiled);

	public static bool IsValidEmail(string email)
	{
		if (string.IsNullOrEmpty(email)) return false;
		string trimmed = email.Trim();
		if (trimmed.Length == 0 || trimmed.Length > 254) return false;
		if (trimmed.Contains(" ") || trimmed.Contains("..")) return false;
		return EmailRegex.IsMatch(trimmed);
	}

	void Start()
	{
		auth = FirebaseAuth.DefaultInstance;
		FirebaseDatabase app = FirebaseDatabase.GetInstance("https://immersivevrclassroom-default-rtdb.firebaseio.com/");
		dbReference = app.RootReference;

		if (toastPanel != null) toastPanel.SetActive(false);

		// Set initial state: Login Active, Register Inactive
		if (loginPanel != null) { loginPanel.gameObject.SetActive(true); loginPanel.FadeIn(); }
		if (registerPanel != null) { registerPanel.gameObject.SetActive(false); }
	}

	// --- Panel Navigation ---
	public void OpenLoginPanel()
	{
		if (loginPanel != null) { loginPanel.gameObject.SetActive(true); loginPanel.FadeIn(); }
		if (registerPanel != null) { registerPanel.FadeOut(); registerPanel.gameObject.SetActive(false); }
	}

	public void OpenRegisterPanel()
	{
		if (registerPanel != null) { registerPanel.gameObject.SetActive(true); registerPanel.FadeIn(); }
		if (loginPanel != null) { loginPanel.FadeOut(); loginPanel.gameObject.SetActive(false); }
	}

	// --- Auth Logic ---
	public void RegisterUser()
	{
		string email = emailRegisterField != null ? emailRegisterField.text.Trim() : "";
		string password = passwordRegisterField != null ? passwordRegisterField.text : "";
		string name = nameRegisterField != null ? nameRegisterField.text.Trim() : "";
		string role = roleRegisterDropdown != null ? roleRegisterDropdown.options[roleRegisterDropdown.value].text : "Student";

		if (string.IsNullOrEmpty(email))
		{
			ShowToast("Please enter an email address.");
			return;
		}

		if (!IsValidEmail(email))
		{
			ShowToast("Please enter a valid email address (e.g. name@domain.com).");
			return;
		}

		if (string.IsNullOrEmpty(password) || password.Length < 6)
		{
			ShowToast("Password must be at least 6 characters.");
			return;
		}

		auth.CreateUserWithEmailAndPasswordAsync(email, password).ContinueWith(task => {
			if (task.IsFaulted)
			{
				ShowToast(task.Exception.ToString().Contains("email address is already in use") ?
					"Email already in use!" : "Registration failed.");
				return;
			}

			string userId = task.Result.User.UserId;
			Dictionary<string, object> userData = new Dictionary<string, object> { { "Name", name }, { "Role", role } };
			dbReference.Child("users").Child(userId).SetValueAsync(userData);
			ShowToast("Success! Account created.");
		});
	}

	public void LoginUser()
	{
		string email = emailLoginField != null ? emailLoginField.text.Trim() : "";
		string password = passwordLoginField != null ? passwordLoginField.text : "";

		if (string.IsNullOrEmpty(email))
		{
			ShowToast("Please enter an email address.");
			return;
		}

		if (!IsValidEmail(email))
		{
			ShowToast("Please enter a valid email address.");
			return;
		}

		auth.SignInWithEmailAndPasswordAsync(email, password).ContinueWith(task => {
			if (task.IsFaulted)
			{
				ShowToast("Login failed! Check your credentials.");
				return;
			}
			ShowToast("Login Successful!");
		});
	}

	public void ShowToast(string message)
	{
		UnityMainThreadDispatcher.Instance().Enqueue(() => {
			toastText.text = message;
			StartCoroutine(ShowToastRoutine());
		});
	}

	IEnumerator ShowToastRoutine()
	{
		ToastSlider slider = toastPanel.GetComponent<ToastSlider>();
		if (slider != null) { slider.SlideIn(); yield return new WaitForSeconds(3); slider.SlideOut(); }
		else { toastPanel.SetActive(true); yield return new WaitForSeconds(3); toastPanel.SetActive(false); }
	}
}
