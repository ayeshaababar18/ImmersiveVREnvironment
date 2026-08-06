using UnityEngine;
using UnityEditor;

public class RemoveMissingScripts : Editor
{
    [MenuItem("ImmersiveVR/Fix Missing Scripts")]
    public static void CleanupMissingScripts()
    {
        string[] prefabPaths = AssetDatabase.FindAssets("t:Prefab");
        int count = 0;

        foreach (string guid in prefabPaths)
        {
            string path = AssetDatabase.GUIDToAssetPath(guid);
            GameObject prefab = AssetDatabase.LoadAssetAtPath<GameObject>(path);
            
            if (prefab != null)
            {
                int removed = GameObjectUtility.RemoveMonoBehavioursWithMissingScript(prefab);
                if (removed > 0)
                {
                    Debug.Log($"Removed {removed} missing scripts from {path}");
                    EditorUtility.SetDirty(prefab);
                    count += removed;
                }
            }
        }

        AssetDatabase.SaveAssets();
        Debug.Log($"Cleanup complete. Removed {count} missing scripts total.");
    }
}
