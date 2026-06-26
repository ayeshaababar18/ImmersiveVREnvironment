using UnityEditor;
using UnityEditor.XR.Management;
using UnityEditor.XR.Management.Metadata;
using UnityEngine;
using UnityEngine.XR.Management;

public static class UnityVrProjectSetup
{
    private const string CardboardLoaderType = "Google.XR.Cardboard.XRLoader";
    private const string XrSettingsAssetPath = "Assets/XR/XRGeneralSettingsPerBuildTarget.asset";

    [MenuItem("ImmersiveVR/Apply Android VR Project Settings")]
    public static void Apply()
    {
        EditorUserBuildSettings.SwitchActiveBuildTarget(BuildTargetGroup.Android, BuildTarget.Android);

        var perBuildTargetSettings = GetOrCreatePerBuildTargetSettings();
        if (!perBuildTargetSettings.HasSettingsForBuildTarget(BuildTargetGroup.Android))
        {
            perBuildTargetSettings.CreateDefaultSettingsForBuildTarget(BuildTargetGroup.Android);
        }

        if (!perBuildTargetSettings.HasManagerSettingsForBuildTarget(BuildTargetGroup.Android))
        {
            perBuildTargetSettings.CreateDefaultManagerSettingsForBuildTarget(BuildTargetGroup.Android);
        }

        XRManagerSettings managerSettings = perBuildTargetSettings.ManagerSettingsForBuildTarget(BuildTargetGroup.Android);
        if (managerSettings != null)
        {
            XRPackageMetadataStore.AssignLoader(managerSettings, CardboardLoaderType, BuildTargetGroup.Android);
            EditorUtility.SetDirty(managerSettings);
        }

        EditorUtility.SetDirty(perBuildTargetSettings);
        AssetDatabase.SaveAssets();
        Debug.Log("Android VR project settings applied: Cardboard XR loader assigned.");
    }

    private static XRGeneralSettingsPerBuildTarget GetOrCreatePerBuildTargetSettings()
    {
        XRGeneralSettingsPerBuildTarget settings;
        if (EditorBuildSettings.TryGetConfigObject(XRGeneralSettings.k_SettingsKey, out settings) && settings != null)
        {
            return settings;
        }

        settings = AssetDatabase.LoadAssetAtPath<XRGeneralSettingsPerBuildTarget>(XrSettingsAssetPath);
        if (settings == null)
        {
            var guids = AssetDatabase.FindAssets("t:XRGeneralSettingsPerBuildTarget");
            if (guids.Length > 0)
            {
                settings = AssetDatabase.LoadAssetAtPath<XRGeneralSettingsPerBuildTarget>(AssetDatabase.GUIDToAssetPath(guids[0]));
            }
        }

        if (settings == null)
        {
            if (!AssetDatabase.IsValidFolder("Assets/XR"))
            {
                AssetDatabase.CreateFolder("Assets", "XR");
            }

            settings = ScriptableObject.CreateInstance<XRGeneralSettingsPerBuildTarget>();
            AssetDatabase.CreateAsset(settings, XrSettingsAssetPath);
        }

        EditorBuildSettings.AddConfigObject(XRGeneralSettings.k_SettingsKey, settings, true);
        return settings;
    }
}
