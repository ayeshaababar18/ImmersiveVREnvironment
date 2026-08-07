using Agora.Rtc;
using UnityEngine;

namespace ImmersiveVREnvironment.Classroom
{
    /// <summary>
    /// Attaches to the ClassroomProjectorScreen to render the Teacher's screen share stream.
    /// </summary>
    public class ProjectorScreenReceiver : MonoBehaviour
    {
        private VideoSurface _videoSurface;

        private void Awake()
        {
            // Add the Agora VideoSurface component dynamically
            _videoSurface = gameObject.AddComponent<VideoSurface>();
        }

        private void OnEnable()
        {
            AgoraVoiceManager.OnRemoteUserJoinedEvent += HandleRemoteUserJoined;
            AgoraVoiceManager.OnRemoteUserLeftEvent += HandleRemoteUserLeft;
        }

        private void OnDisable()
        {
            AgoraVoiceManager.OnRemoteUserJoinedEvent -= HandleRemoteUserJoined;
            AgoraVoiceManager.OnRemoteUserLeftEvent -= HandleRemoteUserLeft;
        }

        private void HandleRemoteUserJoined(uint uid)
        {
            // Assuming the teacher's screen share is the main remote video track
            // Set the video surface to render this remote user's video
            _videoSurface.SetForUser(uid, "", VIDEO_SOURCE_TYPE.VIDEO_SOURCE_REMOTE);
            _videoSurface.SetEnable(true);
            Debug.Log($"[ProjectorScreenReceiver] Rendering video for UID: {uid}");
        }

        private void HandleRemoteUserLeft(uint uid)
        {
            _videoSurface.SetEnable(false);
            Debug.Log($"[ProjectorScreenReceiver] Stopped rendering video for UID: {uid}");
        }
    }
}
