// =============================================================================
// AgoraConfig.cs — Agora App Configuration
// =============================================================================
// Central place for Agora credentials and audio settings.
//
// ⚠️  SETUP REQUIRED:
//     1. Go to https://console.agora.io
//     2. Create a free account → New Project → "Testing" mode (no token)
//     3. Copy the App ID and paste it below as the value of AppId
//
// Token Mode: This project uses App-ID-only mode (no token server required).
// This is fine for FYP demos. For production, generate tokens server-side.
// =============================================================================

namespace ImmersiveVREnvironment.Config
{
    public static class AgoraConfig
    {
        // ─── Replace this with your real Agora App ID from console.agora.io ───
        public const string AppId = "4c1115e9ae774391b2b8f2472e10446c";

        // Token: leave empty string for no-token (App-ID-only) mode
        public const string Token = "";

        // Replace with the public HTTPS URL of AgoraTokenServer.
        public const string TokenServerUrl = "https://YOUR-TOKEN-SERVER-DOMAIN/issueAgoraToken";

        // Audio scenario: AUDIO_SCENARIO_GAME_STREAMING = 3
        // Provides echo cancellation and noise suppression for real-time voice.
        public const int AudioScenario = 3; // AUDIO_SCENARIO_GAME_STREAMING
    }
}
