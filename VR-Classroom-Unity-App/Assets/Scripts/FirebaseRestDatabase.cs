using System;
using System.Collections;
using System.Collections.Generic;
using Firebase;
using UnityEngine;
using UnityEngine.Networking;
using Google.MiniJSON;

/// <summary>
/// Spark-compatible Realtime Database client. It uses the Firebase ID token
/// received from the native Android app and never requires a Cloud Function.
/// Polling is intentional: it is reliable on mobile networks and keeps the
/// Unity build independent of FirebaseAuth sign-in state.
/// </summary>
public sealed class FirebaseRestDatabase : MonoBehaviour
{
    private const string BaseUrl = "https://immersivevrclassroom-default-rtdb.firebaseio.com/";
    private static FirebaseRestDatabase _instance;
    private string _idToken;

    public static FirebaseRestDatabase Instance => _instance;

    public static void Initialize(string idToken)
    {
        if (_instance == null)
        {
            var go = new GameObject(nameof(FirebaseRestDatabase));
            _instance = go.AddComponent<FirebaseRestDatabase>();
            DontDestroyOnLoad(go);
        }
        _instance._idToken = idToken ?? string.Empty;
    }

    public Coroutine Get(string path, Action<object, string> callback)
    {
        return StartCoroutine(Request("GET", path, null, callback));
    }

    public Coroutine Put(string path, object value, Action<string> callback = null)
    {
        return StartCoroutine(Request("PUT", path, value, (_, error) => callback?.Invoke(error)));
    }

    public Coroutine Patch(string path, IDictionary<string, object> value, Action<string> callback = null)
    {
        return StartCoroutine(Request("PATCH", path, value, (_, error) => callback?.Invoke(error)));
    }

    public Coroutine Delete(string path, Action<string> callback = null)
    {
        return StartCoroutine(Request("DELETE", path, null, (_, error) => callback?.Invoke(error)));
    }

    public Coroutine Watch(string path, float intervalSeconds, Action<object> onChanged, Action<string> onError = null)
    {
        return StartCoroutine(WatchLoop(path, Mathf.Max(0.25f, intervalSeconds), onChanged, onError));
    }

    public void StopWatch(Coroutine watch)
    {
        if (watch != null) StopCoroutine(watch);
    }

    private IEnumerator WatchLoop(string path, float interval, Action<object> onChanged, Action<string> onError)
    {
        string previous = null;
        while (true)
        {
            object value = null;
            string error = null;
            yield return Request("GET", path, null, (result, failure) => { value = result; error = failure; });
            if (!string.IsNullOrEmpty(error)) onError?.Invoke(error);
            else
            {
                string current = Json.Serialize(value);
                if (current != previous)
                {
                    previous = current;
                    onChanged?.Invoke(value);
                }
            }
            yield return new WaitForSeconds(interval);
        }
    }

    private IEnumerator Request(string method, string path, object payload, Action<object, string> callback)
    {
        if (string.IsNullOrEmpty(_idToken))
        {
            callback?.Invoke(null, "Firebase ID token is missing.");
            yield break;
        }

        string cleanPath = (path ?? string.Empty).Trim('/');
        string url = BaseUrl + cleanPath + ".json?auth=" + UnityWebRequest.EscapeURL(_idToken);
        UnityWebRequest request;
        if (method == "GET") request = UnityWebRequest.Get(url);
        else if (method == "DELETE") request = UnityWebRequest.Delete(url);
        else
        {
            string body = Json.Serialize(payload);
            request = new UnityWebRequest(url, method)
            {
                uploadHandler = new UploadHandlerRaw(System.Text.Encoding.UTF8.GetBytes(body)),
                downloadHandler = new DownloadHandlerBuffer()
            };
            request.SetRequestHeader("Content-Type", "application/json");
        }

        yield return request.SendWebRequest();
        if (request.result != UnityWebRequest.Result.Success)
        {
            callback?.Invoke(null, request.error ?? "Firebase REST request failed.");
            yield break;
        }

        object result = null;
        string response = request.downloadHandler?.text;
        if (!string.IsNullOrEmpty(response) && response != "null")
        {
            try { result = Json.Deserialize(response); }
            catch (Exception ex) { callback?.Invoke(null, "Invalid Firebase response: " + ex.Message); yield break; }
        }
        callback?.Invoke(result, null);
    }
}
