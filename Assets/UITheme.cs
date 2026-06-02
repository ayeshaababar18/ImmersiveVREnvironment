using UnityEngine;

/// <summary>
/// A ScriptableObject that holds the color palette for the application's UI theme.
/// Create instances via Assets > Create > UI > Theme.
/// </summary>
[CreateAssetMenu(fileName = "NewTheme", menuName = "UI/Theme")]
public class UITheme : ScriptableObject
{
	public Color primaryColor = new Color(0.2f, 0.4f, 0.8f);
	public Color secondaryColor = new Color(0.3f, 0.6f, 0.9f);
	public Color backgroundColor = new Color(0.1f, 0.1f, 0.15f);
	public Color textPrimary = Color.white;
	public Color textOnPrimary = Color.white;
}