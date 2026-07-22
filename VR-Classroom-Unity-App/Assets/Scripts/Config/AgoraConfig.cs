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
        public const string AppId = "e7f456dfef764cab9c2af9e918adb6fe";

        // Token: leave empty string for no-token (App-ID-only) mode
        public const string Token = "";

        // Audio scenario: AUDIO_SCENARIO_EDUCATION = 4
        // Provides echo cancellation, noise suppression, and voice boost
        // optimised for classroom / e-learning use cases.
        public const int AudioScenario = 4; // AUDIO_SCENARIO_EDUCATION
    }
}
