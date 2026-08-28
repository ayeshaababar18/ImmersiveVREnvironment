using System.Collections;
using UnityEngine;
using UnityEngine.Networking;
using Firebase.Database;

namespace ImmersiveVREnvironment.Classroom
{
    public class ProjectorManager : MonoBehaviour
    {
        [Header("Projector Settings")]
        public Renderer projectorScreen;
        public Texture2D placeholderTexture;

        private DatabaseReference _slideRef;
        private string _currentSlideUrl = "";
        private Coroutine _slideWatch;

        private void Start()
        {
            FirebaseUnityBootstrap.RunWhenReady(InitializeFirebaseListeners);
        }

        private void InitializeFirebaseListeners()
        {
            if (projectorScreen == null)
                projectorScreen = GetComponent<Renderer>();

            AndroidIntentReceiver.ReadIntent();
            string roomCode = AndroidIntentReceiver.SharedRoomCode;

            if (string.IsNullOrEmpty(roomCode))
            {
                Debug.LogWarning("[ProjectorManager] No room code found; projector sync disabled.");
                return;
            }

            if (FirebaseRestDatabase.Instance != null)
                _slideWatch = FirebaseRestDatabase.Instance.Watch($"sessions/{roomCode}/currentSlideUrl", 1f, value => ApplySlideUrl(value?.ToString()));
            else
            {
                _slideRef = FirebaseDatabase.DefaultInstance.GetReference("sessions").Child(roomCode).Child("currentSlideUrl");
                _slideRef.ValueChanged += HandleSlideChanged;
            }

            // Apply placeholder initially
            if (placeholderTexture != null && projectorScreen != null)
                projectorScreen.material.mainTexture = placeholderTexture;

            Debug.Log($"[ProjectorManager] Listening for slides on session={roomCode}");
        }

        private void OnDestroy()
        {
            if (FirebaseRestDatabase.Instance != null) FirebaseRestDatabase.Instance.StopWatch(_slideWatch);
            if (_slideRef != null)
                _slideRef.ValueChanged -= HandleSlideChanged;
        }

        private void HandleSlideChanged(object sender, ValueChangedEventArgs args)
        {
            if (args.DatabaseError != null) { Debug.LogError("[ProjectorManager] Firebase DB Error: " + args.DatabaseError.Message); return; }
            ApplySlideUrl(args.Snapshot != null && args.Snapshot.Exists ? args.Snapshot.Value?.ToString() : null);
        }

        private void ApplySlideUrl(string newUrl)
        {
            if (string.IsNullOrEmpty(newUrl))
            {
                _currentSlideUrl = "";
                if (placeholderTexture != null && projectorScreen != null) projectorScreen.material.mainTexture = placeholderTexture;
            }
            else if (newUrl != _currentSlideUrl)
            {
                _currentSlideUrl = newUrl;
                StartCoroutine(DownloadAndApplySlide(newUrl));
            }
        }

        private IEnumerator DownloadAndApplySlide(string url)
        {
            using (UnityWebRequest uwr = UnityWebRequestTexture.GetTexture(url))
            {
                yield return uwr.SendWebRequest();
                if (uwr.result != UnityWebRequest.Result.Success)
                {
                    Debug.LogError($"[ProjectorManager] Download failed: {uwr.error}");
                }
                else
                {
                    Texture2D texture = DownloadHandlerTexture.GetContent(uwr);
                    if (projectorScreen != null && projectorScreen.material != null)
                    {
                        projectorScreen.material.mainTexture = texture;
                        Debug.Log("[ProjectorManager] Slide applied to screen.");
                    }
                }
            }
        }
    }
}
