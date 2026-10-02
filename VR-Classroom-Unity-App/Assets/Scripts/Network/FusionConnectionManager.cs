using System; using System.Collections;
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
        [Tooltip("The VRPlayer prefab with a NetworkObject attached")]
        public NetworkPrefabRef PlayerPrefab;
        
        private NetworkRunner _runner;
        private Dictionary<PlayerRef, NetworkObject> _spawnedCharacters = new Dictionary<PlayerRef, NetworkObject>();
        
        private string _currentRoomName;
        private bool _isReconnecting = false; private Coroutine _reconnectRoutine; private bool _intentionalShutdown;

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

        private void Start()
        {
            AndroidIntentReceiver.ReadIntent();

            // Automatically connect using the room code from the Android Intent
            string roomCode = AndroidIntentReceiver.SharedRoomCode;
            
            // If the room code is empty (e.g. testing in Editor without Intent fallback), use a default
            if (string.IsNullOrEmpty(roomCode))
            {
                roomCode = "DEFAULT_ROOM";
            }
            
            StartGame(roomCode);
        }

        public async void StartGame(string roomName)
        {
            try
            {
                if (_runner == null)
                {
                    Debug.LogError("Cannot start Fusion: NetworkRunner is missing.");
                    return;
                }

                if (string.IsNullOrWhiteSpace(roomName))
                {
                    roomName = "DEFAULT_ROOM";
                }

                _currentRoomName = roomName;
                var sceneManager = gameObject.GetComponent<NetworkSceneManagerDefault>();
                if (sceneManager == null)
                {
                    sceneManager = gameObject.AddComponent<NetworkSceneManagerDefault>();
                }
                
                // The teacher remains in the native Android control console and
                // never acts as a Fusion host. Shared mode lets the first student
                // create the room and every later student join the same VR space.
                var result = await _runner.StartGame(new StartGameArgs()
                {
                    GameMode = GameMode.Shared,
                    SessionName = roomName,
                    PlayerCount = 30,
                    Scene = SceneRef.FromIndex(SceneManager.GetActiveScene().buildIndex),
                    SceneManager = sceneManager
                });

                if (result.Ok)
                {
                    Debug.Log("Successfully joined session: " + roomName);
                    _isReconnecting = false;
                    if (_reconnectRoutine != null) { StopCoroutine(_reconnectRoutine); _reconnectRoutine = null; }
                }
                else
                {
                    Debug.LogError($"Failed to Start: {result.ShutdownReason}");
                }
            }
            catch (Exception ex)
            {
                Debug.LogError("Fusion startup failed without closing Unity: " + ex);
            }
        }

        // Auto-Reconnect Logic (E2-US4)
        public void OnDisconnectedFromServer(NetworkRunner runner, NetDisconnectReason reason)
        {
            Debug.LogWarning($"Disconnected from server: {reason}. Attempting to auto-reconnect...");
            if (!_isReconnecting && !_intentionalShutdown)
            {
                _isReconnecting = true;
                if (_reconnectRoutine != null) StopCoroutine(_reconnectRoutine);
                _reconnectRoutine = StartCoroutine(ReconnectLoop());
            }
        }

        private IEnumerator ReconnectLoop()
        {
            float elapsed = 0f;
            while (elapsed < 60f && _isReconnecting && !_intentionalShutdown)
            {
                yield return new WaitForSeconds(3f);
                elapsed += 3f;
                Debug.Log($"Attempting auto-reconnect ({elapsed:0}s/60s) to session: {_currentRoomName}");
                StartGame(_currentRoomName);
                yield return new WaitForSeconds(2f);
            }
            if (_isReconnecting)
            {
                _isReconnecting = false;
                Debug.LogWarning("Auto-reconnect timed out after 60 seconds.");
            }
            _reconnectRoutine = null;
        }

        public void OnPlayerJoined(NetworkRunner runner, PlayerRef player) 
        { 
            // In Shared mode each device owns and spawns its own avatar. This
            // removes the old dependency on a teacher-hosted Unity instance.
            if (player == runner.LocalPlayer)
            {
                try
                {
                    // Create a unique position for the player.
                    Vector3[] seats = { new Vector3(-5.5f, 1f, -3.5f), new Vector3(-2.8f, 1f, -3.5f), new Vector3(0f, 1f, -3.5f), new Vector3(2.8f, 1f, -3.5f), new Vector3(5.2f, 1f, -3.5f), new Vector3(-5.5f, 1f, -1f), new Vector3(-2.8f, 1f, -1f), new Vector3(0f, 1f, -1f), new Vector3(2.8f, 1f, -1f), new Vector3(5.2f, 1f, -1f) };
                    Vector3 spawnPosition = seats[player.RawEncoded % seats.Length];
                    NetworkObject networkPlayerObject = runner.Spawn(PlayerPrefab, spawnPosition, Quaternion.identity, player);
                    
                    if (networkPlayerObject != null)
                    {
                        _spawnedCharacters[player] = networkPlayerObject;
                    }
                }
                catch (Exception ex)
                {
                    Debug.LogError("Could not spawn network player, keeping scene open: " + ex);
                }
            }
        }

        public void OnPlayerLeft(NetworkRunner runner, PlayerRef player) 
        { 
            if (_spawnedCharacters.TryGetValue(player, out NetworkObject networkObject))
            {
                runner.Despawn(networkObject);
                _spawnedCharacters.Remove(player);
            }
        }
        public void OnInput(NetworkRunner runner, NetworkInput input) { }
        public void OnInputMissing(NetworkRunner runner, PlayerRef player, NetworkInput input) { }
        public void MarkIntentionalShutdown() { _intentionalShutdown = true; _isReconnecting = false; if (_reconnectRoutine != null) StopCoroutine(_reconnectRoutine); }

        public void OnApplicationQuit() { MarkIntentionalShutdown(); }

        public void OnShutdown(NetworkRunner runner, ShutdownReason shutdownReason) { if (!_intentionalShutdown && !_isReconnecting) OnDisconnectedFromServer(runner, NetDisconnectReason.Timeout); }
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
