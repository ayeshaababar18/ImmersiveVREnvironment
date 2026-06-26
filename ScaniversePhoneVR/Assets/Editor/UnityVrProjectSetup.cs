using System.Collections.Generic;
using UnityEditor;
using UnityEditor.XR.Management;
using UnityEngine;
using UnityEngine.XR.Management;

public static class UnityVrProjectSetup
{
    private const string XrSettingsAssetPath = "Assets/XR/XRGeneralSettingsPerBuildTarget.asset";

    [MenuItem("ImmersiveVR/Apply Android VR Project Settings")]
    public static void Apply()
    {
        EditorUserBuildSettings.SwitchActiveBuildTarget(BuildTargetGroup.Android, BuildTarget.Android);

        var perBuildTargetSettings = GetOrCreatePerBuildTargetSettings();
        DisableAndroidXrLoaders(perBuildTargetSettings);
        AssetDatabase.SaveAssets();
        Debug.Log("Android VR project settings applied: native XR loaders disabled for custom stereo phone VR.");
    }

    private static void DisableAndroidXrLoaders(XRGeneralSettingsPerBuildTarget perBuildTargetSettings)
    {
        if (!perBuildTargetSettings.HasSettingsForBuildTarget(BuildTargetGroup.Android))
        {
            return;
        }

        XRManagerSettings managerSettings = perBuildTargetSettings.ManagerSettingsForBuildTarget(BuildTargetGroup.Android);
        if (managerSettings == null)
        {
            return;
        }

        managerSettings.automaticLoading = false;
        managerSettings.automaticRunning = false;
        managerSettings.TrySetLoaders(new List<XRLoader>());
        EditorUtility.SetDirty(managerSettings);
        EditorUtility.SetDirty(perBuildTargetSettings);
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
