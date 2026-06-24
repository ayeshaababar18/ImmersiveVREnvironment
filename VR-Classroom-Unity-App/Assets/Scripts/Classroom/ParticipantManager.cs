using Fusion;
using UnityEngine;

namespace ImmersiveVREnvironment.Classroom
{
    public class ParticipantManager : NetworkBehaviour
    {
        // A networked dictionary to hold player data (e.g., Name, Role)
        [Networked, Capacity(50)]
        public NetworkDictionary<PlayerRef, NetworkString<_32>> NetworkedRoster => default;

        public static ParticipantManager Instance;

        public override void Spawned()
        {
            if (Instance == null) Instance = this;
        }

        // Called when a player joins the room
        public void AddPlayerToRoster(PlayerRef player, string playerName)
        {
            if (HasStateAuthority)
            {
                NetworkedRoster.Set(player, playerName);
                Debug.Log($"Player {playerName} added to roster.");
            }
            else
            {
                RPC_RequestAddPlayer(player, playerName);
            }
        }

        [Rpc(RpcSources.All, RpcTargets.StateAuthority)]
        private void RPC_RequestAddPlayer(PlayerRef player, string playerName)
        {
            NetworkedRoster.Set(player, playerName);
        }

        // Called when a player leaves the room
        public void RemovePlayerFromRoster(PlayerRef player)
        {
            if (HasStateAuthority)
            {
                NetworkedRoster.Remove(player);
                Debug.Log("Player removed from roster.");
            }
        }
    }
}
