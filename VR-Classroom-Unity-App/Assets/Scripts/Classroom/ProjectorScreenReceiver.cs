using Agora.Rtc;
using Firebase.Database;
using UnityEngine;

namespace ImmersiveVREnvironment.Classroom
{
    /// <summary>
    /// Attaches to the ClassroomProjectorScreen to render the Teacher's screen share stream.
    /// </summary>
    public class ProjectorScreenReceiver : MonoBehaviour
    {
        private VideoSurface _videoSurface;
        private DatabaseReference _teacherUidRef;
        private DatabaseReference _screenSharingRef;
        private uint _teacherAgoraUid;
        private bool _screenSharing;
        private bool _listenersAttached;
        private Coroutine _teacherUidWatch;
        private Coroutine _screenWatch;

        private void Awake()
        {
            // Add the Agora VideoSurface component dynamically
            _videoSurface = gameObject.AddComponent<VideoSurface>();
        }

        private void OnEnable()
        {
            FirebaseUnityBootstrap.RunWhenReady(InitializeFirebaseListeners);
        }

        private void InitializeFirebaseListeners()
        {
            if (!isActiveAndEnabled || _listenersAttached) return;
            AndroidIntentReceiver.ReadIntent();
            var roomCode = AndroidIntentReceiver.SharedRoomCode;
            if (string.IsNullOrEmpty(roomCode))
            {
                return;
            }

            if (FirebaseRestDatabase.Instance != null)
            {
                _teacherUidWatch = FirebaseRestDatabase.Instance.Watch(
                        $"sessions/{roomCode}/teacherAgoraUid", 0.75f,
                        value => { uint.TryParse(value?.ToString(), out _teacherAgoraUid); RefreshSurface(); });
                _screenWatch = FirebaseRestDatabase.Instance.Watch(
                        $"sessions/{roomCode}/broadcast/screenSharing", 0.75f,
                        value => { _screenSharing = value is bool b && b; RefreshSurface(); });
                _listenersAttached = true;
                return;
            }

            var sessionRef = FirebaseDatabase.DefaultInstance.GetReference("sessions").Child(roomCode);
            _teacherUidRef = sessionRef.Child("teacherAgoraUid");
            _screenSharingRef = sessionRef.Child("broadcast").Child("screenSharing");
            _teacherUidRef.ValueChanged += OnTeacherUidChanged;
            _screenSharingRef.ValueChanged += OnScreenSharingChanged;
            _listenersAttached = true;
        }

        private void OnDisable()
        {
            if (FirebaseRestDatabase.Instance != null)
            {
                FirebaseRestDatabase.Instance.StopWatch(_teacherUidWatch);
                FirebaseRestDatabase.Instance.StopWatch(_screenWatch);
                _teacherUidWatch = null;
                _screenWatch = null;
            }
            if (_teacherUidRef != null)
            {
                _teacherUidRef.ValueChanged -= OnTeacherUidChanged;
            }
            if (_screenSharingRef != null)
            {
                _screenSharingRef.ValueChanged -= OnScreenSharingChanged;
            }
            _listenersAttached = false;
        }

        private void OnTeacherUidChanged(object sender, ValueChangedEventArgs args)
        {
            uint uid = 0;
            if (args.Snapshot != null && args.Snapshot.Exists)
            {
                uint.TryParse(args.Snapshot.Value?.ToString(), out uid);
            }
            _teacherAgoraUid = uid;
            UnityMainThreadDispatcher.Instance().Enqueue(RefreshSurface);
        }

        private void OnScreenSharingChanged(object sender, ValueChangedEventArgs args)
        {
            _screenSharing = args.Snapshot != null
                             && args.Snapshot.Exists
                             && args.Snapshot.Value is bool value
                             && value;
            UnityMainThreadDispatcher.Instance().Enqueue(RefreshSurface);
        }

        private void RefreshSurface()
        {
            if (!_screenSharing || _teacherAgoraUid == 0)
            {
                _videoSurface.SetEnable(false);
                return;
            }

            _videoSurface.SetForUser(
                _teacherAgoraUid,
                AndroidIntentReceiver.SharedRoomCode,
                VIDEO_SOURCE_TYPE.VIDEO_SOURCE_REMOTE);
            _videoSurface.SetEnable(true);
            Debug.Log($"[ProjectorScreenReceiver] Rendering teacher screen UID: {_teacherAgoraUid}");
        }
    }
}
