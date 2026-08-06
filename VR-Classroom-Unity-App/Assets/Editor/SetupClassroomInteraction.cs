using UnityEditor;
using UnityEditor.SceneManagement;
using UnityEngine;
using ImmersiveVREnvironment.Classroom;
using System.IO;

public static class SetupClassroomInteraction
{
    public static void Run()
    {
        string scenePath = "Assets/Scenes/ScaniverseOptimizedVR.unity";
        
        if (!File.Exists(scenePath))
        {
            Debug.LogError($"[SetupClassroomInteraction] Scene not found at {scenePath}");
            EditorApplication.Exit(1);
            return;
        }

        var scene = EditorSceneManager.OpenScene(scenePath);

        // Setup Projector
        var existingProjector = Object.FindObjectOfType<ProjectorManager>();
        if (existingProjector == null)
        {
            GameObject projectorGO = GameObject.CreatePrimitive(PrimitiveType.Quad);
            projectorGO.name = "ClassroomProjectorScreen";
            projectorGO.transform.position = new Vector3(0, 3, 5); // In front of the class
            projectorGO.transform.localScale = new Vector3(8, 4.5f, 1); // 16:9 ratio
            
            var projManager = projectorGO.AddComponent<ProjectorManager>();
            projManager.projectorScreen = projectorGO.GetComponent<Renderer>();
            
            Debug.Log("[SetupClassroomInteraction] Created ClassroomProjectorScreen with ProjectorManager.");
        }
        else
        {
            Debug.Log("[SetupClassroomInteraction] ProjectorManager already exists in scene.");
        }

        // Setup Whiteboard
        var existingWhiteboard = Object.FindObjectOfType<Whiteboard>();
        if (existingWhiteboard == null)
        {
            GameObject whiteboardGO = GameObject.CreatePrimitive(PrimitiveType.Quad);
            whiteboardGO.name = "ClassroomWhiteboard";
            whiteboardGO.transform.position = new Vector3(-6, 2, 5); // To the left of projector
            whiteboardGO.transform.localScale = new Vector3(4, 3, 1); // 4:3 ratio
            
            whiteboardGO.AddComponent<Whiteboard>();
            
            Debug.Log("[SetupClassroomInteraction] Created ClassroomWhiteboard with Whiteboard.");
        }
        else
        {
            Debug.Log("[SetupClassroomInteraction] Whiteboard already exists in scene.");
        }

        // Save scene
        EditorSceneManager.MarkSceneDirty(scene);
        EditorSceneManager.SaveScene(scene, scenePath);
        Debug.Log("[SetupClassroomInteraction] Scene setup complete and saved.");

        EditorApplication.Exit(0);
    }
}
