using System.IO;
using System;
using System.Reflection;
using UnityEditor;
using UnityEditor.Build.Reporting;

public static class CommandLineBuild
{
    [MenuItem("ImmersiveVR/Build APK (Android)")]
    public static void BuildScaniverseStaticScene()
    {
        var outputDir = Path.Combine(Directory.GetCurrentDirectory(), "Builds");
        Directory.CreateDirectory(outputDir);

        PlayerSettings.productName = "VR Scaniverse Environment";
        PlayerSettings.SetApplicationIdentifier(BuildTargetGroup.Android, "com.cust.vrenvironment.scaniverse");
        PlayerSettings.bundleVersion = "1.0";
        PlayerSettings.Android.bundleVersionCode = 10;
        PlayerSettings.Android.minSdkVersion = AndroidSdkVersions.AndroidApiLevel26;
        PlayerSettings.SetScriptingBackend(BuildTargetGroup.Android, ScriptingImplementation.IL2CPP);
        PlayerSettings.Android.targetArchitectures = AndroidArchitecture.ARM64;
        PlayerSettings.defaultInterfaceOrientation = UIOrientation.LandscapeLeft;
        PlayerSettings.allowedAutorotateToPortrait = false;
        PlayerSettings.allowedAutorotateToPortraitUpsideDown = false;
        PlayerSettings.allowedAutorotateToLandscapeLeft = true;
        PlayerSettings.allowedAutorotateToLandscapeRight = true;
        SetFastIl2CppCodeGeneration();

        var options = new BuildPlayerOptions
        {
            scenes = new[] { "Assets/Scenes/ScaniverseOptimizedVR.unity" },
            locationPathName = Path.Combine(outputDir, "UnityVRScaniverse-Optimized.apk"),
            target = BuildTarget.Android,
            options = BuildOptions.None
        };

        var report = BuildPipeline.BuildPlayer(options);
        if (report.summary.result != BuildResult.Succeeded)
        {
            throw new System.Exception("Scaniverse Android build failed: " + report.summary.result);
        }
    }

    public static void BuildAndroidSampleScene()
    {
        Cardboard360TestBuild.CreateOrReplaceScene();

        var outputDir = Path.Combine(Directory.GetCurrentDirectory(), "Builds");
        Directory.CreateDirectory(outputDir);

        PlayerSettings.productName = "VR Classroom Unity";
        PlayerSettings.SetApplicationIdentifier(BuildTargetGroup.Android, "com.cust.vrenvironment");
        PlayerSettings.bundleVersion = "0.8";
        PlayerSettings.Android.bundleVersionCode = 8;
        PlayerSettings.Android.minSdkVersion = AndroidSdkVersions.AndroidApiLevel26;
        PlayerSettings.SetScriptingBackend(BuildTargetGroup.Android, ScriptingImplementation.IL2CPP);
        PlayerSettings.SetIl2CppCompilerConfiguration(BuildTargetGroup.Android, Il2CppCompilerConfiguration.Debug);
        PlayerSettings.Android.targetArchitectures = AndroidArchitecture.ARM64;
        PlayerSettings.defaultInterfaceOrientation = UIOrientation.LandscapeLeft;
        PlayerSettings.allowedAutorotateToPortrait = false;
        PlayerSettings.allowedAutorotateToPortraitUpsideDown = false;
        PlayerSettings.allowedAutorotateToLandscapeLeft = true;
        PlayerSettings.allowedAutorotateToLandscapeRight = true;
        SetFastIl2CppCodeGeneration();

        var options = new BuildPlayerOptions
        {
            scenes = new[] { "Assets/Scenes/Cardboard360TestScene.unity" },
            locationPathName = Path.Combine(outputDir, "UnityVRClassroom-ARM64-FirebasePackage.apk"),
            target = BuildTarget.Android,
            options = BuildOptions.None
        };

        var report = BuildPipeline.BuildPlayer(options);
        if (report.summary.result != BuildResult.Succeeded)
        {
            throw new System.Exception("Android build failed: " + report.summary.result);
        }
    }

    private static void SetFastIl2CppCodeGeneration()
    {
        var enumType = Type.GetType("UnityEditor.Il2CppCodeGeneration, UnityEditor");
        if (enumType == null)
        {
            return;
        }

        var method = typeof(PlayerSettings).GetMethod(
            "SetIl2CppCodeGeneration",
            BindingFlags.Public | BindingFlags.Static,
            null,
            new[] { typeof(BuildTargetGroup), enumType },
            null);

        try
        {
            var optimizeSize = Enum.Parse(enumType, "OptimizeSize");
            if (method != null)
            {
                method.Invoke(null, new[] { (object)BuildTargetGroup.Android, optimizeSize });
            }

            var namedBuildTargetType = Type.GetType("UnityEditor.Build.NamedBuildTarget, UnityEditor");
            if (namedBuildTargetType == null)
            {
                return;
            }

            var androidTarget = namedBuildTargetType.GetProperty("Android", BindingFlags.Public | BindingFlags.Static)?.GetValue(null);
            var namedMethod = typeof(PlayerSettings).GetMethod(
                "SetIl2CppCodeGeneration",
                BindingFlags.Public | BindingFlags.Static,
                null,
                new[] { namedBuildTargetType, enumType },
                null);

            if (androidTarget != null && namedMethod != null)
            {
                namedMethod.Invoke(null, new[] { androidTarget, optimizeSize });
            }
        }
        catch
        {
            // Older Unity versions may use a different enum name; keep building with the current setting.
        }
    }
}
