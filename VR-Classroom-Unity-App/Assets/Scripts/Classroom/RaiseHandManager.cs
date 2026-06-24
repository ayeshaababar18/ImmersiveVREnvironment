using Fusion;
using UnityEngine;

namespace ImmersiveVREnvironment.Classroom
{
    public class RaiseHandManager : NetworkBehaviour
    {
        public static RaiseHandManager Instance;

        public override void Spawned()
        {
            if (Instance == null) Instance = this;
        }

        // Student calls this from their UI button
        public void RaiseHand(string studentName)
        {
            RPC_RaiseHand(studentName);
        }

        [Rpc(RpcSources.All, RpcTargets.StateAuthority)]
        private void RPC_RaiseHand(string studentName)
        {
            // Only the teacher (State Authority) will execute this
            Debug.Log($"Student {studentName} has raised their hand!");
            // ToDo: Update the Teacher's UI to show the raised hand notification
            ShowRaiseHandNotificationUI(studentName);
        }

        private void ShowRaiseHandNotificationUI(string studentName)
        {
            // Update Teacher UI
            Debug.Log($"[UI update] {studentName} raised hand.");
        }
    }
}
