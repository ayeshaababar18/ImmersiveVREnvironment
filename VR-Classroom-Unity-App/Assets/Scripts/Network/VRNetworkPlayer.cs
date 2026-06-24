using Fusion;
using System.Collections;
using Photon.Voice.PUN;
using Photon.Voice.Unity;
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
        public PhotonVoiceView voiceView;

        public override void Spawned()
        {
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
