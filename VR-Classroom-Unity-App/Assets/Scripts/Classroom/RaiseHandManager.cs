// =============================================================================
// RaiseHandManager.cs — VR Raise-Hand & Attendance Logger
// =============================================================================
// Responsibilities:
//   1. When the student taps the Cardboard button (or presses Space in Editor),
//      toggle their raisedHand flag in Firebase RTDB.
//   2. On session join, write a joinedAt timestamp to attendance/<roomCode>/<userId>
//   3. On session leave (OnDestroy), write a leftAt timestamp.
//
// Firebase Structure written by this script:
//   sessions/<roomCode>/participants/<userId>/raisedHand  : bool
//   attendance/<roomCode>/<userId>/displayName            : string
//   attendance/<roomCode>/<userId>/joinedAt               : long (epoch ms)
//   attendance/<roomCode>/<userId>/leftAt                 : long (epoch ms)
// =============================================================================

using System;
using Firebase.Database;
using UnityEngine;

namespace ImmersiveVREnvironment.Classroom
{
    [DisallowMultipleComponent]
    public class RaiseHandManager : MonoBehaviour
    {
        // ── Inspector wiring ──────────────────────────────────────────────────
        [Header("VR UI (Optional)")]
        [Tooltip("Assign a UI Text to show hand state, e.g. '✋ Hand Raised'")]
        public UnityEngine.UI.Text handStatusLabel;

        // ── State ─────────────────────────────────────────────────────────────
        private bool _handRaised;
        private string _roomCode;
        private string _userId;
        private bool _isTeacher;

        private DatabaseReference _handRef;      // sessions/<room>/participants/<uid>/raisedHand
        private DatabaseReference _attendanceRef; // attendance/<room>/<uid>

        private static bool _attendanceWritten;

        // ── Unity Lifecycle ───────────────────────────────────────────────────

        private void Start()
        {
            FirebaseUnityBootstrap.RunWhenReady(InitializeFirebaseListeners);
        }

        private void InitializeFirebaseListeners()
        {
            AndroidIntentReceiver.ReadIntent();

            _roomCode  = AndroidIntentReceiver.SharedRoomCode;
            _userId    = AndroidIntentReceiver.SharedUserId;
            _isTeacher = AndroidIntentReceiver.SharedIsTeacher;

            if (string.IsNullOrEmpty(_roomCode) || string.IsNullOrEmpty(_userId))
            {
                Debug.LogWarning("[RaiseHand] Room code or user ID missing — hand & attendance features disabled.");
                enabled = false;
                return;
            }

            _handRef = FirebaseDatabase.DefaultInstance
                .GetReference("sessions")
                .Child(_roomCode)
                .Child("participants")
                .Child(_userId)
                .Child("raisedHand");

            _attendanceRef = FirebaseDatabase.DefaultInstance
                .GetReference("attendance")
                .Child(_roomCode)
                .Child(_userId);

            // Listen to remote hand state so UI stays in sync
            _handRef.ValueChanged += OnHandStateChanged;

            // Log attendance (only once per app launch to avoid duplicates)
            if (!_attendanceWritten)
            {
                _attendanceWritten = true;
                WriteAttendanceJoin();
            }

            UpdateHandLabel();
        }

        private void OnDestroy()
        {
            if (_handRef != null)
                _handRef.ValueChanged -= OnHandStateChanged;

            WriteAttendanceLeave();
        }

        // ── Input Detection ───────────────────────────────────────────────────

        private void Update()
        {
            // Teachers don't raise hands
            if (_isTeacher) return;

            // Cardboard button = screen tap on Android; Space bar in Editor
            bool tapped = Input.GetMouseButtonDown(0) || Input.GetKeyDown(KeyCode.Space);
            if (tapped)
            {
                ToggleHand();
            }
        }

        // ── Core Logic ────────────────────────────────────────────────────────

        public void ToggleHand()
        {
            if (_handRef == null) return;

            _handRaised = !_handRaised;
            _handRef.SetValueAsync(_handRaised)
                .ContinueWith(task =>
                {
                    if (task.IsFaulted)
                        Debug.LogError($"[RaiseHand] Firebase write failed: {task.Exception}");
                    else
                        Debug.Log($"[RaiseHand] Hand state → {_handRaised}");
                });

            UpdateHandLabel();
        }

        // Called when Firebase confirms the new value (or another device changes it)
        private void OnHandStateChanged(object sender, ValueChangedEventArgs args)
        {
            if (args.DatabaseError != null) return;
            if (args.Snapshot.Exists && args.Snapshot.Value is bool val)
            {
                _handRaised = val;
                // UI updates must happen on main thread
                UnityMainThreadDispatcher.Instance().Enqueue(UpdateHandLabel);
            }
        }

        private void UpdateHandLabel()
        {
            if (handStatusLabel == null) return;
            handStatusLabel.text = _handRaised ? "✋ Hand Raised — Tap to Lower" : "Tap to Raise Hand";
            handStatusLabel.color = _handRaised ? Color.yellow : Color.white;
        }

        // ── Attendance ────────────────────────────────────────────────────────

        private void WriteAttendanceJoin()
        {
            if (_attendanceRef == null) return;

            // Get display name from SharedConnectedTeacher if teacher, else "Student"
            string displayName = _isTeacher
                ? ("Teacher-" + _userId.Substring(0, Math.Min(6, _userId.Length)))
                : ("Student-" + _userId.Substring(0, Math.Min(6, _userId.Length)));

            var data = new System.Collections.Generic.Dictionary<string, object>
            {
                { "displayName", displayName },
                { "userId",      _userId },
                { "joinedAt",    DateTimeOffset.UtcNow.ToUnixTimeMilliseconds() },
                { "isTeacher",   _isTeacher }
            };

            _attendanceRef.SetValueAsync(data)
                .ContinueWith(task =>
                {
                    if (task.IsFaulted)
                        Debug.LogError($"[Attendance] Join write failed: {task.Exception}");
                    else
                        Debug.Log("[Attendance] Join logged.");
                });
        }

        private void WriteAttendanceLeave()
        {
            if (_attendanceRef == null) return;

            _attendanceRef.Child("leftAt")
                .SetValueAsync(DateTimeOffset.UtcNow.ToUnixTimeMilliseconds())
                .ContinueWith(task =>
                {
                    if (task.IsFaulted)
                        Debug.LogError($"[Attendance] Leave write failed: {task.Exception}");
                    else
                        Debug.Log("[Attendance] Leave logged.");
                });
        }
    }
}
