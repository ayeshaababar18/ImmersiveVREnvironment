using Fusion;
using Photon.Voice.Unity;
using System.Collections;
using UnityEngine;

namespace ImmersiveVREnvironment.Classroom
{
    public class AudioManager : NetworkBehaviour
    {
        public static AudioManager Instance;

        public override void Spawned()
        {
            if (Instance == null) Instance = this;
            StartCoroutine(RequestMicrophonePermission());
            SetLocalMicrophoneMuted(false);
        }

        // Teacher calls this method from their UI button
        public void TriggerMuteAll()
        {
            if (HasStateAuthority) // Assuming teacher has state authority
            {
                RPC_MuteAllClients();
            }
        }

        [Rpc(RpcSources.StateAuthority, RpcTargets.All)]
        private void RPC_MuteAllClients()
        {
            // Ignore muting on the teacher's side
            if (HasStateAuthority) return;

            Debug.Log("Teacher has muted everyone.");
            // Logic to disable the local microphone or mute audio source goes here
            // e.g., PhotonVoiceNetwork.Instance.PrimaryRecorder.TransmitEnabled = false;
            MuteLocalMicrophone();
        }

        private void MuteLocalMicrophone()
        {
            SetLocalMicrophoneMuted(true);
            Debug.Log("Local microphone muted by Mute All command.");
        }

        public static void SetLocalMicrophoneMuted(bool muted)
        {
            var recorders = FindObjectsOfType<Recorder>();
            foreach (var recorder in recorders)
            {
                recorder.TransmitEnabled = !muted;
                recorder.RecordingEnabled = !muted;
            }

            Debug.Log($"Local microphone transmit state: {(muted ? "muted" : "enabled")}");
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
