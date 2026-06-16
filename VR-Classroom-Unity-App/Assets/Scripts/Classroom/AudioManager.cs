using Fusion;
using UnityEngine;

namespace ImmersiveVREnvironment.Classroom
{
    public class AudioManager : NetworkBehaviour
    {
        public static AudioManager Instance;

        public override void Spawned()
        {
            if (Instance == null) Instance = this;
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
            // ToDo: Implement actual integration with Photon Voice or Unity Audio
            Debug.Log("Local microphone muted by Mute All command.");
        }
    }
}
