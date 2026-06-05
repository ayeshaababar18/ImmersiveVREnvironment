using UnityEngine;
using UnityEngine.UI;
using TMPro;

/// <summary>
/// Automatically applies colors from a UITheme asset to this GameObject's UI components.
/// </summary>
[ExecuteInEditMode]
public class ThemeApplier : MonoBehaviour
{
    public enum ColorRole { Primary, Secondary, Background, TextPrimary, TextOnPrimary }

    [SerializeField] private UITheme theme;
    [SerializeField] private ColorRole role;

    private Image image;
    private TextMeshProUGUI text;

    void OnValidate() => ApplyTheme();
    void Awake() => ApplyTheme();

    public void ApplyTheme()
    {
        if (theme == null) return;

        Color targetColor = GetColorFromRole();

        // Check for Image component
        if (image == null) image = GetComponent<Image>();
        if (image != null) image.color = targetColor;

        // Check for TMP component
        if (text == null) text = GetComponent<TextMeshProUGUI>();
        if (text != null) text.color = targetColor;
    }

    private Color GetColorFromRole()
    {
        switch (role)
        {
            case ColorRole.Primary: return theme.primaryColor;
            case ColorRole.Secondary: return theme.secondaryColor;
            case ColorRole.Background: return theme.backgroundColor;
            case ColorRole.TextPrimary: return theme.textPrimary;
            case ColorRole.TextOnPrimary: return theme.textOnPrimary;
            default: return Color.white;
        }
    }
}
