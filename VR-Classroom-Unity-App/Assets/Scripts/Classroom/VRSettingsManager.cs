// =============================================================================
// VRSettingsManager.cs — E3-US5: VR Settings Screen
// =============================================================================
// Creates a World Space settings panel at runtime, triggered by a long-press
// (hold finger 1.5s on non-projector area, or press Escape in Editor).
//
// Panel contains:
//   • Volume slider   -> AudioListener.volume
//   • Graphics buttons: Low / Medium / High -> QualitySettings
//   • Close button
//
// All settings saved with PlayerPrefs.
// =============================================================================

using UnityEngine;
using UnityEngine.UI;

namespace ImmersiveVREnvironment.Classroom
{
    [DefaultExecutionOrder(500)]
    public sealed class VRSettingsManager : MonoBehaviour
    {
        // ── Constants ─────────────────────────────────────────────────────────
        private const string PrefVolume   = "VR_Volume";
        private const string PrefQuality  = "VR_Quality";
        private const float  HoldSeconds  = 1.5f;

        // ── State ─────────────────────────────────────────────────────────────
        private Canvas  _canvas;
        private Slider  _volumeSlider;
        private Text    _qualityLabel;
        private bool    _panelVisible;
        private float   _holdTimer;
        private int     _qualityLevel; // 0=Low 1=Medium 2=High

        // ── Lifecycle ─────────────────────────────────────────────────────────

        private void Start()
        {
            LoadSettings();
            BuildUI();
        }

        private void Update()
        {
            HandleHoldInput();

            // Editor shortcut
            if (Input.GetKeyDown(KeyCode.Escape))
                TogglePanel();
        }

        // ── Input ─────────────────────────────────────────────────────────────

        private void HandleHoldInput()
        {
            if (Input.GetMouseButton(1)) // Right-click OR volume button on Android (remapped)
            {
                _holdTimer += Time.deltaTime;
                if (_holdTimer >= HoldSeconds)
                {
                    _holdTimer = 0f;
                    TogglePanel();
                }
            }
            else
            {
                _holdTimer = 0f;
            }
        }

        private void TogglePanel()
        {
            _panelVisible = !_panelVisible;
            if (_canvas != null)
            {
                _canvas.gameObject.SetActive(_panelVisible);

                if (_panelVisible)
                {
                    // Position panel 2m in front of camera at eye level
                    Camera cam = Camera.main;
                    if (cam != null)
                    {
                        _canvas.transform.position = cam.transform.position + cam.transform.forward * 2f;
                        _canvas.transform.rotation = Quaternion.LookRotation(_canvas.transform.position - cam.transform.position);
                    }
                }
            }
        }

        // ── Settings Persistence ──────────────────────────────────────────────

        private void LoadSettings()
        {
            float vol   = PlayerPrefs.GetFloat(PrefVolume, 1f);
            _qualityLevel = PlayerPrefs.GetInt(PrefQuality, 1);

            AudioListener.volume          = Mathf.Clamp01(vol);
            QualitySettings.SetQualityLevel(_qualityLevel, true);
        }

        private void SaveSettings()
        {
            PlayerPrefs.SetFloat(PrefVolume,  AudioListener.volume);
            PlayerPrefs.SetInt(PrefQuality,   _qualityLevel);
            PlayerPrefs.Save();
        }

        // ── UI Construction ───────────────────────────────────────────────────

        private void BuildUI()
        {
            // Root Canvas (World Space)
            var canvasGO = new GameObject("VRSettingsCanvas");
            _canvas = canvasGO.AddComponent<Canvas>();
            _canvas.renderMode = RenderMode.WorldSpace;
            canvasGO.AddComponent<GraphicRaycaster>();

            var rt = _canvas.GetComponent<RectTransform>();
            rt.sizeDelta = new Vector2(500, 350);
            rt.localScale = Vector3.one * 0.003f;

            // Background panel
            var bg = CreatePanel(canvasGO.transform, new Vector2(500, 350), new Color(0.05f, 0.05f, 0.12f, 0.97f));

            // Title
            CreateLabel(bg.transform, "⚙  VR Settings", 22, new Vector2(0, 130), Color.white);

            // Volume label
            CreateLabel(bg.transform, "Volume", 14, new Vector2(-160, 60), Color.gray);

            // Volume slider
            var sliderGO = new GameObject("VolumeSlider");
            sliderGO.transform.SetParent(bg.transform, false);
            _volumeSlider = sliderGO.AddComponent<Slider>();
            _volumeSlider.GetComponent<RectTransform>().sizeDelta = new Vector2(350, 25);
            _volumeSlider.GetComponent<RectTransform>().anchoredPosition = new Vector2(20, 60);
            _volumeSlider.minValue = 0f;
            _volumeSlider.maxValue = 1f;
            _volumeSlider.value    = AudioListener.volume;
            _volumeSlider.wholeNumbers = false;

            // Add visual fill to slider
            var fill = new GameObject("Fill");
            fill.transform.SetParent(_volumeSlider.transform, false);
            var fillImage = fill.AddComponent<Image>();
            fillImage.color = new Color(0.3f, 0.7f, 1f);
            _volumeSlider.fillRect = fill.GetComponent<RectTransform>();
            _volumeSlider.fillRect.sizeDelta = Vector2.zero;

            _volumeSlider.onValueChanged.AddListener(OnVolumeChanged);

            // Graphics quality label
            CreateLabel(bg.transform, "Graphics Quality", 14, new Vector2(-120, -10), Color.gray);
            _qualityLabel = CreateLabel(bg.transform, GetQualityName(), 16, new Vector2(130, -10), Color.yellow);

            // Quality buttons
            CreateButton(bg.transform, "Low",    new Vector2(-140, -60), () => SetQuality(0));
            CreateButton(bg.transform, "Medium", new Vector2(0,    -60), () => SetQuality(1));
            CreateButton(bg.transform, "High",   new Vector2(140,  -60), () => SetQuality(2));

            // Close button
            CreateButton(bg.transform, "✕  Close", new Vector2(0, -130), () =>
            {
                SaveSettings();
                TogglePanel();
            }, new Color(0.8f, 0.2f, 0.2f));

            // Start hidden
            canvasGO.SetActive(false);
        }

        private void OnVolumeChanged(float value)
        {
            AudioListener.volume = value;
        }

        private void SetQuality(int level)
        {
            _qualityLevel = level;
            QualitySettings.SetQualityLevel(level, true);
            if (_qualityLabel != null) _qualityLabel.text = GetQualityName();
            Debug.Log($"[VRSettings] Graphics quality → {GetQualityName()}");
        }

        private string GetQualityName()
        {
            return _qualityLevel switch
            {
                0 => "Low",
                1 => "Medium",
                2 => "High",
                _ => "Medium"
            };
        }

        // ── UI Helpers ────────────────────────────────────────────────────────

        private static GameObject CreatePanel(Transform parent, Vector2 size, Color color)
        {
            var go = new GameObject("Panel");
            go.transform.SetParent(parent, false);
            var img = go.AddComponent<Image>();
            img.color = color;
            var rt = go.GetComponent<RectTransform>();
            rt.sizeDelta = size;
            rt.anchoredPosition = Vector2.zero;
            return go;
        }

        private static Text CreateLabel(Transform parent, string text, int fontSize, Vector2 pos, Color color)
        {
            var go = new GameObject("Label_" + text.Substring(0, Mathf.Min(8, text.Length)));
            go.transform.SetParent(parent, false);
            var txt = go.AddComponent<Text>();
            txt.text      = text;
            txt.fontSize  = fontSize;
            txt.color     = color;
            txt.alignment = TextAnchor.MiddleCenter;
            txt.font      = Resources.GetBuiltinResource<Font>("LegacyRuntime.ttf");
            var rt = go.GetComponent<RectTransform>();
            rt.sizeDelta       = new Vector2(300, 30);
            rt.anchoredPosition = pos;
            return txt;
        }

        private static void CreateButton(Transform parent, string label, Vector2 pos, System.Action onClick,
            Color? bgColor = null)
        {
            var go  = new GameObject("Btn_" + label);
            go.transform.SetParent(parent, false);
            var img = go.AddComponent<Image>();
            img.color = bgColor ?? new Color(0.15f, 0.4f, 0.8f);
            var btn = go.AddComponent<Button>();
            btn.targetGraphic = img;
            btn.onClick.AddListener(() => onClick?.Invoke());
            var rt = go.GetComponent<RectTransform>();
            rt.sizeDelta       = new Vector2(120, 38);
            rt.anchoredPosition = pos;
            CreateLabel(go.transform, label, 13, Vector2.zero, Color.white);
        }
    }
}
