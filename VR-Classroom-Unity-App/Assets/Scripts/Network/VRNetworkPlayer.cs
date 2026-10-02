using Fusion;
using System.Collections; using System.Collections.Generic;
using Photon.Voice.PUN;
using Photon.Voice.Unity; using ImmersiveVREnvironment.Classroom;
using UnityEngine;

namespace ImmersiveVREnvironment.Network
{
    /// <summary>
    /// Handles enabling/disabling VR and Audio components based on network authority.
    /// Attach this to the root of the VRPlayer prefab.
    /// </summary>
    public class VRNetworkPlayer : NetworkBehaviour
    {
        [Header("Local Player Components")]
        [Tooltip("The camera representing the player's head")]
        public Camera playerCamera;
        
        [Tooltip("The audio listener, usually on the camera")]
        public AudioListener audioListener;
        
        [Tooltip("The XR Controllers (Left/Right Hands)")]
        public GameObject[] xrControllers;

        [Header("Photon Voice 2")]
        [Tooltip("The PhotonVoiceView attached to this prefab")]
        public PhotonVoiceView voiceView; public float movementSpeed = 2f; public float movementLimit = 45f; [Networked, Capacity(64)] public NetworkString<_64> FirebaseUserId { get; set; } [Networked, Capacity(64)] public NetworkString<_64> DisplayName { get; set; } [Networked, Capacity(32)] public NetworkString<_32> AvatarId { get; set; }

        private void Awake()
        {
            if (GetComponent<NetworkTransform>() == null) gameObject.AddComponent<NetworkTransform>();
        }

        public override void Spawned()
        {
            if (HasStateAuthority && !string.IsNullOrEmpty(AndroidIntentReceiver.SharedUserId)) FirebaseUserId = AndroidIntentReceiver.SharedUserId;
            StartCoroutine(InitializeFirebaseIdentity());
            // Only enable these components if this is the local player (has State Authority or Input Authority)
            // Assuming Client-hosted or Shared mode where the owner has StateAuthority over their avatar
            bool isLocalPlayer = HasStateAuthority; 
            
            // Or if you are using Server-Client mode with Input Authority:
            // bool isLocalPlayer = HasInputAuthority;

            if (!isLocalPlayer)
            {
                // Disable Remote Player's Camera so we don't look through their eyes
                if (playerCamera != null)
                {
                    playerCamera.enabled = false;
                }

                // Disable Remote Player's AudioListener so we don't hear from their perspective
                if (audioListener != null)
                {
                    audioListener.enabled = false;
                }

                // Disable XR Controllers on the remote avatar so our hands don't move their hands
                foreach (var controller in xrControllers)
                {
                    if (controller != null)
                    {
                        controller.SetActive(false);
                    }
                }
                
                // If there's an XR Origin or XRRig on the prefab, we could disable that too, 
                // but usually disabling camera and controllers is enough.
            }
            else
            {
                StartCoroutine(RequestMicrophonePermission());
                // It IS the local player. 
                // Ensure Voice recording is enabled for us
                if (voiceView != null && voiceView.RecorderInUse != null)
                {
                    voiceView.RecorderInUse.TransmitEnabled = true;
                    voiceView.RecorderInUse.RecordingEnabled = true;
                }
                
                // We could also enforce camera/audio are ON here just in case they were disabled in the prefab
                if (playerCamera != null) playerCamera.enabled = true;
                if (audioListener != null) audioListener.enabled = true;
                foreach (var controller in xrControllers)
                {
                    if (controller != null) controller.SetActive(true);
                }
            }
        }

        public override void FixedUpdateNetwork()
        {
            if (Static360ClassroomSetup.IsStaticScene) return;
            if (!HasStateAuthority) return;
            float horizontal = Input.GetAxisRaw("Horizontal");
            float vertical = Input.GetAxisRaw("Vertical");
            Vector3 forward = playerCamera != null ? playerCamera.transform.forward : transform.forward;
            Vector3 right = playerCamera != null ? playerCamera.transform.right : transform.right;
            forward.y = 0f;
            right.y = 0f;
            Vector3 direction = (forward.normalized * vertical + right.normalized * horizontal);
            if (direction.sqrMagnitude > 1f) direction.Normalize();
            transform.position += direction * movementSpeed * Runner.DeltaTime;
            transform.position = new Vector3(Mathf.Clamp(transform.position.x, -movementLimit, movementLimit), transform.position.y, Mathf.Clamp(transform.position.z, -movementLimit, movementLimit));
        }

        private IEnumerator InitializeFirebaseIdentity()
        {
            for (int attempt = 0; attempt < 60 && string.IsNullOrEmpty(FirebaseUserId.ToString()); attempt++) yield return null;
            string userId = FirebaseUserId.ToString();
            if (string.IsNullOrEmpty(userId)) yield break;

            if (HasStateAuthority)
            {
                AvatarId = string.IsNullOrEmpty(AndroidIntentReceiver.SharedAvatarString) ? "Avatar Alpha" : AndroidIntentReceiver.SharedAvatarString;
                DisplayName = userId;
                if (FirebaseRestDatabase.Instance != null)
                {
                    FirebaseRestDatabase.Instance.Get("users/" + userId, (value, error) =>
                    {
                        var data = value as IDictionary;
                        if (data != null)
                        {
                            if (data["avatarId"] != null) AvatarId = data["avatarId"].ToString();
                            if (data["displayName"] != null) DisplayName = data["displayName"].ToString();
                            UpdateVisualIdentity();
                        }
                    });
                }
            }

            for (int attempt = 0; attempt < 60 && string.IsNullOrEmpty(DisplayName.ToString()); attempt++) yield return null;
            UpdateVisualIdentity();
            var indicator = GetComponentInChildren<ImmersiveVREnvironment.Classroom.RaiseHandIndicator>(true);
            if (indicator != null) indicator.Initialize(userId);
        }
private void UpdateVisualIdentity()
        {
            string label = string.IsNullOrEmpty(DisplayName.ToString()) ? FirebaseUserId.ToString() : DisplayName.ToString();
            gameObject.name = "VRPlayer-" + label;
            var nameplate = transform.Find("Nameplate");
            if (nameplate == null)
            {
                var go = new GameObject("Nameplate");
                go.transform.SetParent(transform, false);
                go.transform.localPosition = new Vector3(0f, 2.7f, 0f);
                var text = go.AddComponent<TextMesh>();
                text.anchor = TextAnchor.MiddleCenter;
                text.alignment = TextAlignment.Center;
                text.characterSize = 0.08f;
                text.fontSize = 48;
                nameplate = go.transform;
            }
            var mesh = nameplate.GetComponent<TextMesh>();
            if (mesh != null) mesh.text = label.Length > 24 ? label.Substring(0, 21) + "..." : label;

            Color tint = Color.white;
            string avatar = AvatarId.ToString();
            if (avatar == "Avatar Beta") tint = new Color(0.35f, 0.65f, 1f);
            else if (avatar == "Avatar Gamma") tint = new Color(1f, 0.55f, 0.25f);
            else if (avatar == "Avatar Delta") tint = new Color(0.55f, 1f, 0.45f);
            foreach (var renderer in GetComponentsInChildren<Renderer>(true))
            {
                if (renderer.name == "SpeakerGlow") continue;
                renderer.material.color = tint;
            }
        }

        private static IEnumerator RequestMicrophonePermission()
        {
            if (Application.HasUserAuthorization(UserAuthorization.Microphone))
            {
                yield break;
            }

            yield return Application.RequestUserAuthorization(UserAuthorization.Microphone);
        }
    }
}
