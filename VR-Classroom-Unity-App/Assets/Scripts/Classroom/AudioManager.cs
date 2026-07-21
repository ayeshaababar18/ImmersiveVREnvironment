// =============================================================================
// AudioManager.cs — Networked Audio Control (Photon Fusion RPC layer)
// =============================================================================
// This class handles the NETWORK signalling side of audio control via
// Photon Fusion RPCs. The actual microphone muting is delegated to
// AgoraVoiceManager, which controls the Agora RTC engine.
//
// Split of responsibilities:
//   • AudioManager (this class) — Fusion RPC "mute all" broadcast from teacher
//   • FirebaseAudioMuteSync     — Firebase listener for per-participant mute
//   • AgoraVoiceManager         — Agora engine: actual mic mute/unmute
//
// The teacher calls TriggerMuteAll() from their UI. This sends a Fusion RPC
// to ALL clients, which each call AgoraVoiceManager.Instance.SetMuted(true).
// =============================================================================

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

        // ─── Teacher-side: Mute All via Fusion RPC ──────────────────────────

        /// <summary>
        /// Called by the teacher's UI button to mute all students in the session.
        /// Sends a Fusion RPC to every connected client.
        /// Note: Firebase's isMuted flag is the primary mute signal for late-joiners.
        ///       This RPC provides an instant in-session signal for connected peers.
        /// </summary>
        public void TriggerMuteAll()
        {
            if (HasStateAuthority)
            {
                RPC_MuteAllClients(true);
            }
        }

        /// <summary>
        /// Called by the teacher's UI button to unmute all students.
        /// </summary>
        public void TriggerUnmuteAll()
        {
            if (HasStateAuthority)
            {
                RPC_MuteAllClients(false);
            }
        }

        [Rpc(RpcSources.StateAuthority, RpcTargets.All)]
        private void RPC_MuteAllClients(bool muted)
        {
            // Teachers are never muted by a "mute all" command
            if (HasStateAuthority)
            {
                Debug.Log($"[AudioManager] Received RPC_MuteAllClients({muted}) — skipping self (teacher).");
                return;
            }

            Debug.Log($"[AudioManager] Received RPC_MuteAllClients({muted}) — applying to local mic via Agora.");
            AgoraVoiceManager.Instance?.SetMuted(muted);
        }

        // ─── Static helper: kept for any legacy callers ──────────────────────

        /// <summary>
        /// Direct mute/unmute shortcut. Prefer calling AgoraVoiceManager.Instance.SetMuted()
        /// directly in new code. This wrapper is kept for backward compatibility.
        /// </summary>
        public static void SetLocalMicrophoneMuted(bool muted)
        {
            if (AgoraVoiceManager.Instance != null)
            {
                AgoraVoiceManager.Instance.SetMuted(muted);
            }
            else
            {
                Debug.LogWarning("[AudioManager] AgoraVoiceManager.Instance is null — mute signal lost.");
            }
        }
    }
}
