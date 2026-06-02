using UnityEngine;
using UnityEngine.UI;
using TMPro;

/// <summary>
/// Automatically applies colors from a UITheme asset to UI components.
/// </summary>
public class ThemeApplier : MonoBehaviour
{
	public UITheme theme;

	public enum Role { Primary, Secondary, Background, TextPrimary, TextOnPrimary }
	public Role role;

	void Start()
	{
		ApplyTheme();
	}

	public void ApplyTheme()
	{
		if (theme == null) return;

		Color targetColor = role switch
		{
			Role.Primary => theme.primaryColor,
			Role.Secondary => theme.secondaryColor,
			Role.Background => theme.backgroundColor,
			Role.TextPrimary => theme.textPrimary,
			Role.TextOnPrimary => theme.textOnPrimary,
			_ => Color.white
		};

		// Apply to Image (Buttons, Panels)
		Image img = GetComponent<Image>();
		if (img != null) img.color = targetColor;

		// Apply to Text (TMP)
		TextMeshProUGUI txt = GetComponent<TextMeshProUGUI>();
		if (txt != null) txt.color = targetColor;
	}
}