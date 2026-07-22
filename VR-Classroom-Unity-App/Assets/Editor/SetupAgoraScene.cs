using UnityEditor;
using UnityEditor.SceneManagement;
using UnityEngine;
using ImmersiveVREnvironment.Classroom;
using System.IO;

public static class SetupAgoraScene
{
    public static void Run()
    {
        string scenePath = "Assets/Scenes/ScaniverseOptimizedVR.unity";
        
        // Ensure scene exists
        if (!File.Exists(scenePath))
        {
            Debug.LogError($"[SetupAgoraScene] Scene not found at {scenePath}");
            EditorApplication.Exit(1);
            return;
        }

        // Open scene
        var scene = EditorSceneManager.OpenScene(scenePath);

        // Check if AgoraVoiceManager already exists
        var existingManager = Object.FindObjectOfType<AgoraVoiceManager>();
        if (existingManager != null)
        {
            Debug.Log("[SetupAgoraScene] AgoraVoiceManager already exists in the scene.");
        }
        else
        {
            // Create GameObject and add component
            GameObject go = new GameObject("AgoraVoiceManager");
            go.AddComponent<AgoraVoiceManager>();
            
            // Mark scene as dirty and save
            EditorSceneManager.MarkSceneDirty(scene);
            EditorSceneManager.SaveScene(scene, scenePath);
            Debug.Log("[SetupAgoraScene] Added AgoraVoiceManager to scene and saved.");
        }

        EditorApplication.Exit(0);
    }
}
