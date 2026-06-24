using System.IO;
using UnityEditor;
using UnityEditor.SceneManagement;
using UnityEngine;

public static class Cardboard360TestBuild
{
    private const string ScenePath = "Assets/Scenes/Cardboard360TestScene.unity";
    private const string SkyboxPath = "Assets/ClassroomSkybox.mat";
    private const string OutputPath = "Builds/Cardboard360Test.apk";

    public static void BuildAndroid()
    {
        CreateOrReplaceScene();

        EditorUserBuildSettings.SwitchActiveBuildTarget(
            BuildTargetGroup.Android,
            BuildTarget.Android);

        PlayerSettings.productName = "Cardboard 360 Test";
        PlayerSettings.Android.bundleVersionCode = 5;
        PlayerSettings.bundleVersion = "0.5";
        PlayerSettings.defaultInterfaceOrientation = UIOrientation.LandscapeLeft;
        PlayerSettings.allowedAutorotateToPortrait = false;
        PlayerSettings.allowedAutorotateToPortraitUpsideDown = false;
        PlayerSettings.allowedAutorotateToLandscapeLeft = true;
        PlayerSettings.allowedAutorotateToLandscapeRight = true;

        Directory.CreateDirectory("Builds");

        var report = BuildPipeline.BuildPlayer(new BuildPlayerOptions
        {
            scenes = new[] { ScenePath },
            locationPathName = OutputPath,
            target = BuildTarget.Android,
            options = BuildOptions.None
        });

        if (report.summary.result != UnityEditor.Build.Reporting.BuildResult.Succeeded)
        {
            throw new System.Exception($"Cardboard 360 test build failed: {report.summary.result}");
        }

        Debug.Log($"[Cardboard360TestBuild] APK built at {OutputPath}");
    }

    public static void CreateOrReplaceScene()
    {
        Directory.CreateDirectory("Assets/Scenes");

        var scene = EditorSceneManager.NewScene(NewSceneSetup.EmptyScene, NewSceneMode.Single);
        scene.name = "Cardboard360TestScene";

        var skybox = AssetDatabase.LoadAssetAtPath<Material>(SkyboxPath);
        if (skybox == null)
        {
            throw new FileNotFoundException($"Missing skybox material at {SkyboxPath}");
        }

        RenderSettings.skybox = skybox;
        RenderSettings.ambientMode = UnityEngine.Rendering.AmbientMode.Skybox;
        RenderSettings.ambientIntensity = 1f;

        var cameraObject = new GameObject("Main Camera");
        cameraObject.tag = "MainCamera";
        cameraObject.transform.position = Vector3.zero;
        cameraObject.transform.rotation = Quaternion.identity;

        var camera = cameraObject.AddComponent<Camera>();
        camera.clearFlags = CameraClearFlags.Skybox;
        camera.fieldOfView = 75f;
        camera.nearClipPlane = 0.03f;
        camera.farClipPlane = 1000f;
        camera.stereoTargetEye = StereoTargetEyeMask.Both;

        cameraObject.AddComponent<AudioListener>();

        var lightObject = new GameObject("Reference Light");
        lightObject.transform.rotation = Quaternion.Euler(50f, -30f, 0f);
        var light = lightObject.AddComponent<Light>();
        light.type = LightType.Directional;
        light.intensity = 0.5f;

        EditorSceneManager.SaveScene(scene, ScenePath);
        AssetDatabase.SaveAssets();
        Debug.Log($"[Cardboard360TestBuild] Test scene saved at {ScenePath}");
    }
}
