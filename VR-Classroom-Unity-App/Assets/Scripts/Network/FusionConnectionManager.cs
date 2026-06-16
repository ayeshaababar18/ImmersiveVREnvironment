using System;
using System.Collections.Generic;
using Fusion;
using Fusion.Sockets;
using UnityEngine;
using UnityEngine.SceneManagement;

namespace ImmersiveVREnvironment.Network
{
    public class FusionConnectionManager : MonoBehaviour, INetworkRunnerCallbacks
    {
        public NetworkRunner RunnerPrefab;
        private NetworkRunner _runner;
        private string _currentRoomName;
        private bool _isReconnecting = false;
        private bool _isTeacher = false;

        private void Awake()
        {
            if (_runner == null)
            {
                _runner = gameObject.GetComponent<NetworkRunner>();
                if (_runner == null)
                {
                    _runner = gameObject.AddComponent<NetworkRunner>();
                }
                _runner.ProvideInput = true;
                _runner.AddCallbacks(this);
            }
        }

        public async void StartGame(string roomName, bool isTeacher)
        {
            _currentRoomName = roomName;
            _isTeacher = isTeacher;
            
            // Start or join (creates a new session if it doesn't exist)
            var result = await _runner.StartGame(new StartGameArgs()
            {
                GameMode = isTeacher ? GameMode.Host : GameMode.Client,
                SessionName = roomName,
                Scene = SceneManager.GetActiveScene().buildIndex,
                SceneManager = gameObject.AddComponent<NetworkSceneManagerDefault>()
            });

            if (result.Ok)
            {
                Debug.Log("Successfully joined session: " + roomName);
                _isReconnecting = false;
            }
            else
            {
                Debug.LogError($"Failed to Start: {result.ShutdownReason}");
            }
        }

        // Auto-Reconnect Logic (E2-US4)
        public void OnDisconnectedFromServer(NetworkRunner runner, NetDisconnectReason reason)
        {
            Debug.LogWarning($"Disconnected from server: {reason}. Attempting to auto-reconnect...");
            if (!_isReconnecting)
            {
                _isReconnecting = true;
                Invoke(nameof(AttemptReconnect), 3f); // Retry after 3 seconds
            }
        }

        private void AttemptReconnect()
        {
            Debug.Log("Attempting auto-reconnect to session: " + _currentRoomName);
            StartGame(_currentRoomName, _isTeacher); 
        }

        public void OnPlayerJoined(NetworkRunner runner, PlayerRef player) { }
        public void OnPlayerLeft(NetworkRunner runner, PlayerRef player) { }
        public void OnInput(NetworkRunner runner, NetworkInput input) { }
        public void OnInputMissing(NetworkRunner runner, PlayerRef player, NetworkInput input) { }
        public void OnShutdown(NetworkRunner runner, ShutdownReason shutdownReason) { }
        public void OnConnectedToServer(NetworkRunner runner) { }
        public void OnConnectRequest(NetworkRunner runner, NetworkRunnerCallbackArgs.ConnectRequest request, byte[] token) { }
        public void OnConnectFailed(NetworkRunner runner, NetAddress remoteAddress, NetConnectFailedReason reason) { }
        public void OnUserSimulationMessage(NetworkRunner runner, SimulationMessagePtr message) { }
        public void OnSessionListUpdated(NetworkRunner runner, List<SessionInfo> sessionList) { }
        public void OnCustomAuthenticationResponse(NetworkRunner runner, Dictionary<string, object> data) { }
        public void OnHostMigration(NetworkRunner runner, HostMigrationToken hostMigrationToken) { }
        public void OnReliableDataReceived(NetworkRunner runner, PlayerRef player, ReliableKey key, ArraySegment<byte> data) { }
        public void OnReliableDataProgress(NetworkRunner runner, PlayerRef player, ReliableKey key, float progress) { }
        public void OnSceneLoadDone(NetworkRunner runner) { }
        public void OnSceneLoadStart(NetworkRunner runner) { }
        public void OnObjectExitAOI(NetworkRunner runner, NetworkObject obj, PlayerRef player) { }
        public void OnObjectEnterAOI(NetworkRunner runner, NetworkObject obj, PlayerRef player) { }
    }
}
