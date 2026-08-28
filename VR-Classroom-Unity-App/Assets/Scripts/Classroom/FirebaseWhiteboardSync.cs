using Firebase.Database;
using System.Collections.Generic;
using System.Collections;
using UnityEngine;

namespace ImmersiveVREnvironment.Classroom
{
    [RequireComponent(typeof(Whiteboard))]
    public class FirebaseWhiteboardSync : MonoBehaviour
    {
        private Whiteboard _whiteboard;
        private DatabaseReference _whiteboardRef;
        private Coroutine _restWatch;
        private HashSet<string> _drawnStrokeIds = new HashSet<string>();

        private void Start()
        {
            FirebaseUnityBootstrap.RunWhenReady(InitializeFirebaseListeners);
        }

        private void InitializeFirebaseListeners()
        {
            _whiteboard = GetComponent<Whiteboard>();

            AndroidIntentReceiver.ReadIntent();
            string roomCode = AndroidIntentReceiver.SharedRoomCode;

            if (string.IsNullOrEmpty(roomCode))
            {
                Debug.Log("[FirebaseWhiteboardSync] No room code found; whiteboard sync disabled.");
                return;
            }

            // Spark builds use the authenticated REST bridge; keep the SDK
            // listener below for existing editor/legacy scenes.
            if (FirebaseRestDatabase.Instance != null)
            {
                _restWatch = FirebaseRestDatabase.Instance.Watch(
                        $"sessions/{roomCode}/whiteboard/strokes", 0.5f,
                        OnRestStrokesChanged);
                return;
            }

            _whiteboardRef = FirebaseDatabase.DefaultInstance
                .GetReference("sessions")
                .Child(roomCode)
                .Child("whiteboard");

            // Listen for new strokes
            _whiteboardRef.Child("strokes").ChildAdded += OnStrokeAdded;
            
            // Listen for changes to clear board if strokes are removed
            _whiteboardRef.Child("strokes").ValueChanged += OnStrokesChanged;
        }

        private void OnDestroy()
        {
            if (_restWatch != null && FirebaseRestDatabase.Instance != null)
            {
                FirebaseRestDatabase.Instance.StopWatch(_restWatch);
            }
            if (_whiteboardRef != null)
            {
                _whiteboardRef.Child("strokes").ChildAdded -= OnStrokeAdded;
                _whiteboardRef.Child("strokes").ValueChanged -= OnStrokesChanged;
            }
        }

        private void OnRestStrokesChanged(object value)
        {
            var strokes = value as IDictionary;
            if (strokes == null)
            {
                _drawnStrokeIds.Clear();
                _whiteboard?.ClearLocal();
                return;
            }

            foreach (DictionaryEntry entry in strokes)
            {
                string strokeId = entry.Key as string;
                if (string.IsNullOrEmpty(strokeId) || _drawnStrokeIds.Contains(strokeId)) continue;
                var stroke = entry.Value as IDictionary;
                if (stroke == null) continue;
                _drawnStrokeIds.Add(strokeId);
                string hexColor = stroke["color"] as string;
                float size = ToFloat(stroke["size"], 10f);
                Color color = Color.black;
                if (!string.IsNullOrEmpty(hexColor)) ColorUtility.TryParseHtmlString(hexColor, out color);
                var points = new List<Vector2>();
                var rawPoints = stroke["points"] as IList;
                if (rawPoints != null)
                {
                    foreach (object raw in rawPoints)
                    {
                        var point = raw as IDictionary;
                        if (point == null) continue;
                        points.Add(new Vector2(ToFloat(point["x"], 0f), 1f - ToFloat(point["y"], 0f)));
                    }
                }
                if (points.Count > 0) _whiteboard.DrawStroke(points, color, size);
            }
        }

        private static float ToFloat(object value, float fallback)
        {
            return value == null || !float.TryParse(value.ToString(), out float parsed) ? fallback : parsed;
        }

        private void OnStrokeAdded(object sender, ChildChangedEventArgs args)
        {
            if (args.Snapshot == null || !args.Snapshot.Exists) return;
            
            string strokeId = args.Snapshot.Key;
            if (_drawnStrokeIds.Contains(strokeId)) return;
            _drawnStrokeIds.Add(strokeId);

            // Parse stroke
            try
            {
                string hexColor = args.Snapshot.Child("color").Value as string;
                float size = 10f;
                if (args.Snapshot.Child("size").Value != null)
                {
                    size = float.Parse(args.Snapshot.Child("size").Value.ToString());
                }

                Color color = Color.black;
                if (!string.IsNullOrEmpty(hexColor) && ColorUtility.TryParseHtmlString(hexColor, out Color parsedColor))
                {
                    color = parsedColor;
                }

                List<Vector2> points = new List<Vector2>();
                var pointsSnap = args.Snapshot.Child("points");
                if (pointsSnap.Exists)
                {
                    foreach (var pointSnap in pointsSnap.Children)
                    {
                        float x = float.Parse(pointSnap.Child("x").Value.ToString());
                        float y = float.Parse(pointSnap.Child("y").Value.ToString());
                        
                        // Android UI is usually top-left origin, Unity Texture is bottom-left
                        // We need to invert Y axis so it matches
                        points.Add(new Vector2(x, 1.0f - y)); 
                    }
                }

                if (points.Count > 0)
                {
                    // Draw on main thread
                    UnityMainThreadDispatcher.Instance().Enqueue(() => {
                        _whiteboard.DrawStroke(points, color, size);
                    });
                }
            }
            catch (System.Exception e)
            {
                Debug.LogError($"[FirebaseWhiteboardSync] Failed to parse stroke: {e.Message}");
            }
        }

        private void OnStrokesChanged(object sender, ValueChangedEventArgs args)
        {
            // If strokes node is entirely missing/null, the board was cleared
            if (args.Snapshot == null || !args.Snapshot.Exists)
            {
                UnityMainThreadDispatcher.Instance().Enqueue(() => {
                    _drawnStrokeIds.Clear();
                    _whiteboard.ClearLocal();
                });
            }
        }
    }
}
