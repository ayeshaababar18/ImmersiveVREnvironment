using System.IO;
using UnityEditor;
using UnityEditor.SceneManagement;
using UnityEngine;
using UnityEngine.Rendering;
using UnityEngine.SceneManagement;
using UnityEngine.SpatialTracking;

public static class CreateOptimizedGlbVrScene
{
    private const string ModelPath = "Assets/OptimizedGlbModel/OptimizedClassroom.obj";
    private const string TexturePath = "Assets/OptimizedGlbModel/OptimizedClassroomTexture.jpg";
    private const string MaterialPath = "Assets/OptimizedGlbModel/OptimizedClassroomUnity.mat";
    private const string ScenePath = "Assets/Scenes/OptimizedGlbClassroomVR.unity";

    [MenuItem("ImmersiveVR/Create Optimized GLB VR Scene")]
    public static void CreateScene()
    {
        Directory.CreateDirectory("Assets/Scenes");

        ConfigureImportSettings();
        AssetDatabase.Refresh();

        var scene = EditorSceneManager.NewScene(NewSceneSetup.EmptyScene, NewSceneMode.Single);
        RenderSettings.ambientMode = AmbientMode.Flat;
        RenderSettings.ambientLight = new Color(0.74f, 0.76f, 0.78f);
        RenderSettings.fog = false;

        var material = CreateMobileMaterial();
        var prefab = AssetDatabase.LoadAssetAtPath<GameObject>(ModelPath);
        if (prefab == null)
        {
            throw new FileNotFoundException("Optimized classroom OBJ was not imported by Unity.", ModelPath);
        }

        var model = (GameObject)PrefabUtility.InstantiatePrefab(prefab);
        model.name = "Optimized Classroom Model";
        Undo.RegisterCreatedObjectUndo(model, "Create optimized classroom model");
        var modelBounds = CenterAndScale(model);
        ApplyMaterialAndStaticFlags(model, material);

        CreateCameraRig(modelBounds);
        CreateLighting();
        CreateGroundPlane();

        EditorSceneManager.SaveScene(scene, ScenePath);
        EditorBuildSettings.scenes = new[]
        {
            new EditorBuildSettingsScene(ScenePath, true)
        };

        ConfigurePlayerSettings();
        AssetDatabase.SaveAssets();
        AssetDatabase.Refresh();
        Debug.Log("Optimized GLB VR scene created at " + ScenePath);
    }

    private static void ConfigureImportSettings()
    {
        var modelImporter = AssetImporter.GetAtPath(ModelPath) as ModelImporter;
        if (modelImporter != null)
        {
            modelImporter.globalScale = 1f;
            modelImporter.meshCompression = ModelImporterMeshCompression.Medium;
            modelImporter.isReadable = false;
            modelImporter.importBlendShapes = false;
            modelImporter.importCameras = false;
            modelImporter.importLights = false;
            modelImporter.importVisibility = false;
            modelImporter.importAnimation = false;
            modelImporter.optimizeMeshPolygons = true;
            modelImporter.optimizeMeshVertices = true;
            modelImporter.indexFormat = ModelImporterIndexFormat.Auto;
            modelImporter.SaveAndReimport();
        }

        var textureImporter = AssetImporter.GetAtPath(TexturePath) as TextureImporter;
        if (textureImporter != null)
        {
            textureImporter.textureType = TextureImporterType.Default;
            textureImporter.mipmapEnabled = true;
            textureImporter.maxTextureSize = 2048;
            textureImporter.textureCompression = TextureImporterCompression.Compressed;
            textureImporter.crunchedCompression = true;
            textureImporter.compressionQuality = 65;
            textureImporter.SaveAndReimport();
        }
    }

    private static Material CreateMobileMaterial()
    {
        var shader = Shader.Find("Mobile/Diffuse") ?? Shader.Find("Universal Render Pipeline/Simple Lit") ?? Shader.Find("Standard");
        var material = new Material(shader)
        {
            name = "OptimizedClassroomUnity"
        };

        var texture = AssetDatabase.LoadAssetAtPath<Texture2D>(TexturePath);
        material.mainTexture = texture;
        material.color = Color.white;
        AssetDatabase.CreateAsset(material, MaterialPath);
        return material;
    }

    [MenuItem("ImmersiveVR/Place VR Camera In Classroom Center")]
    public static void PlaceCameraInClassroomCenter()
    {
        var model = GameObject.Find("Optimized Classroom Model");
        var rig = GameObject.Find("VR Camera Rig");
        if (model == null || rig == null)
        {
            Debug.LogError("Optimized Classroom Model or VR Camera Rig was not found. Create the optimized scene first.");
            return;
        }

        var bounds = CalculateBounds(model);
        PlaceRigAtClassroomCenter(rig.transform, bounds);
        EditorSceneManager.MarkSceneDirty(SceneManager.GetActiveScene());
        Debug.Log("VR Camera Rig moved to classroom center.");
    }

    private static Bounds CenterAndScale(GameObject model)
    {
        var bounds = CalculateBounds(model);

        model.transform.position = -bounds.center;
        model.transform.position += Vector3.up * 0.02f;

        var maxSize = Mathf.Max(bounds.size.x, bounds.size.y, bounds.size.z);
        if (maxSize > 0.01f)
        {
            model.transform.localScale = Vector3.one * (9.5f / maxSize);
        }

        return CalculateBounds(model);
    }

    private static Bounds CalculateBounds(GameObject model)
    {
        var renderers = model.GetComponentsInChildren<Renderer>();
        var bounds = renderers[0].bounds;
        foreach (var renderer in renderers)
        {
            bounds.Encapsulate(renderer.bounds);
        }

        return bounds;
    }

    private static void ApplyMaterialAndStaticFlags(GameObject model, Material material)
    {
        foreach (var renderer in model.GetComponentsInChildren<Renderer>())
        {
            renderer.sharedMaterial = material;
            renderer.shadowCastingMode = ShadowCastingMode.Off;
            renderer.receiveShadows = false;
            GameObjectUtility.SetStaticEditorFlags(renderer.gameObject, StaticEditorFlags.BatchingStatic | StaticEditorFlags.OccluderStatic);
        }
    }

    private static void CreateCameraRig(Bounds modelBounds)
    {
        var rig = new GameObject("VR Camera Rig");
        PlaceRigAtClassroomCenter(rig.transform, modelBounds);

        var cameraObject = new GameObject("Main Camera");
        cameraObject.tag = "MainCamera";
        cameraObject.transform.SetParent(rig.transform, false);
        cameraObject.transform.localPosition = Vector3.zero;
        cameraObject.transform.localRotation = Quaternion.identity;

        var camera = cameraObject.AddComponent<Camera>();
        camera.clearFlags = CameraClearFlags.Skybox;
        camera.nearClipPlane = 0.03f;
        camera.farClipPlane = 60f;
        camera.fieldOfView = 70f;
        camera.allowHDR = false;
        camera.allowMSAA = false;

        var audioListener = cameraObject.AddComponent<AudioListener>();
        audioListener.enabled = true;

        var trackedPose = cameraObject.AddComponent<TrackedPoseDriver>();
        trackedPose.SetPoseSource(TrackedPoseDriver.DeviceType.GenericXRDevice, TrackedPoseDriver.TrackedPose.Center);
        trackedPose.trackingType = TrackedPoseDriver.TrackingType.RotationAndPosition;
        trackedPose.updateType = TrackedPoseDriver.UpdateType.UpdateAndBeforeRender;

        rig.AddComponent<CardboardVrRuntime>();
    }

    private static void PlaceRigAtClassroomCenter(Transform rig, Bounds modelBounds)
    {
        rig.position = new Vector3(modelBounds.center.x, modelBounds.min.y + 1.45f, modelBounds.center.z);
        rig.rotation = Quaternion.identity;
        rig.localScale = Vector3.one;
    }

    private static void CreateLighting()
    {
        var lightObject = new GameObject("Soft Directional Light");
        var light = lightObject.AddComponent<Light>();
        light.type = LightType.Directional;
        light.intensity = 0.85f;
        light.shadows = LightShadows.None;
        lightObject.transform.rotation = Quaternion.Euler(45f, -35f, 0f);
    }

    private static void CreateGroundPlane()
    {
        var ground = GameObject.CreatePrimitive(PrimitiveType.Plane);
        ground.name = "Neutral Ground Plane";
        ground.transform.position = Vector3.zero;
        ground.transform.localScale = Vector3.one * 8f;
        var renderer = ground.GetComponent<Renderer>();
        renderer.sharedMaterial = new Material(Shader.Find("Mobile/Diffuse") ?? Shader.Find("Standard"))
        {
            color = new Color(0.48f, 0.50f, 0.49f)
        };
        renderer.shadowCastingMode = ShadowCastingMode.Off;
        renderer.receiveShadows = false;
    }

    private static void ConfigurePlayerSettings()
    {
        EditorUserBuildSettings.SwitchActiveBuildTarget(BuildTargetGroup.Android, BuildTarget.Android);
        PlayerSettings.productName = "VR Classroom 3D";
        PlayerSettings.SetApplicationIdentifier(BuildTargetGroup.Android, "com.vrclassroom.unity3d");
        PlayerSettings.Android.minSdkVersion = AndroidSdkVersions.AndroidApiLevel26;
        PlayerSettings.SetScriptingBackend(BuildTargetGroup.Android, ScriptingImplementation.IL2CPP);
        PlayerSettings.Android.targetArchitectures = AndroidArchitecture.ARM64;
        PlayerSettings.defaultInterfaceOrientation = UIOrientation.LandscapeLeft;
        PlayerSettings.allowedAutorotateToPortrait = false;
        PlayerSettings.allowedAutorotateToPortraitUpsideDown = false;
        PlayerSettings.allowedAutorotateToLandscapeLeft = true;
        PlayerSettings.allowedAutorotateToLandscapeRight = true;
        PlayerSettings.MTRendering = true;
        PlayerSettings.gpuSkinning = false;
        QualitySettings.vSyncCount = 0;
        QualitySettings.antiAliasing = 0;
        QualitySettings.shadows = ShadowQuality.Disable;
        QualitySettings.pixelLightCount = 1;
        Application.targetFrameRate = 60;
    }
}
