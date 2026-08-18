using Firebase.Database;
using System.Collections.Generic;
using UnityEngine;

namespace ImmersiveVREnvironment.Classroom
{
    [RequireComponent(typeof(Whiteboard))]
    public class FirebaseWhiteboardSync : MonoBehaviour
    {
        private Whiteboard _whiteboard;
        private DatabaseReference _whiteboardRef;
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
            if (_whiteboardRef != null)
            {
                _whiteboardRef.Child("strokes").ChildAdded -= OnStrokeAdded;
                _whiteboardRef.Child("strokes").ValueChanged -= OnStrokesChanged;
            }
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
