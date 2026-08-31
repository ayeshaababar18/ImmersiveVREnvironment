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
        private Coroutine _handWatch;
        private string _handPath;
        private string _attendancePath;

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

            _handPath = $"sessions/{_roomCode}/participants/{_userId}/raisedHand";
            _attendancePath = $"attendance/{_roomCode}/{_userId}";
            if (FirebaseRestDatabase.Instance != null)
                _handWatch = FirebaseRestDatabase.Instance.Watch(_handPath, 0.75f, value => ApplyHandState(value is bool b && b));
            else
            {
                _handRef = FirebaseDatabase.DefaultInstance.GetReference(_handPath);
                _attendanceRef = FirebaseDatabase.DefaultInstance.GetReference(_attendancePath);
                _handRef.ValueChanged += OnHandStateChanged;
            }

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
            if (FirebaseRestDatabase.Instance != null) FirebaseRestDatabase.Instance.StopWatch(_handWatch);
            if (_handRef != null)
                _handRef.ValueChanged -= OnHandStateChanged;

            WriteAttendanceLeave();
        }

        // ── Input Detection ───────────────────────────────────────────────────

        private void Update()
        {
            // Teachers don't raise hands
            if (_isTeacher) return;

            // The visible side-panel button is the only mobile trigger. Keep a keyboard shortcut for Editor QA.
            bool tapped = Application.isEditor && Input.GetKeyDown(KeyCode.Space);
            if (tapped)
            {
                ToggleHand();
            }
        }

        // ── Core Logic ────────────────────────────────────────────────────────

        public void ToggleHand()
        {
            if (string.IsNullOrEmpty(_handPath)) return;
            _handRaised = !_handRaised;
            if (FirebaseRestDatabase.Instance != null)
                FirebaseRestDatabase.Instance.Put(_handPath, _handRaised, error => { if (!string.IsNullOrEmpty(error)) Debug.LogError("[RaiseHand] REST write failed: " + error); });
            else
                _handRef.SetValueAsync(_handRaised);
            UpdateHandLabel();
        }

        private void OnHandStateChanged(object sender, ValueChangedEventArgs args)
        {
            if (args.DatabaseError == null && args.Snapshot.Exists && args.Snapshot.Value is bool value) ApplyHandState(value);
        }

        private void ApplyHandState(bool raised)
        {
            _handRaised = raised;
            UpdateHandLabel();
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
            if (string.IsNullOrEmpty(_attendancePath)) return;
            string displayName = (_isTeacher ? "Teacher-" : "Student-") + _userId.Substring(0, Math.Min(6, _userId.Length));
            var data = new System.Collections.Generic.Dictionary<string, object>
            {
                { "displayName", displayName }, { "userId", _userId },
                { "joinedAt", DateTimeOffset.UtcNow.ToUnixTimeMilliseconds() }, { "isTeacher", _isTeacher }
            };
            if (FirebaseRestDatabase.Instance != null) FirebaseRestDatabase.Instance.Put(_attendancePath, data);
            else _attendanceRef.SetValueAsync(data);
        }

        private void WriteAttendanceLeave()
        {
            if (string.IsNullOrEmpty(_attendancePath)) return;
            long leftAt = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();
            if (FirebaseRestDatabase.Instance != null) FirebaseRestDatabase.Instance.Put(_attendancePath + "/leftAt", leftAt);
            else _attendanceRef.Child("leftAt").SetValueAsync(leftAt);
        }
    }
}
