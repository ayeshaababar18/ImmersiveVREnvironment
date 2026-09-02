using UnityEngine;
using UnityEngine.UI;
using ImmersiveVREnvironment.Classroom;

/// <summary>Collapsible controls kept in the lower-right corner of the VR view.</summary>
public sealed class RuntimeClassroomControls : MonoBehaviour
{
    private Canvas _canvas; private GameObject _panel; private Text _micLabel; private Text _handLabel; private Text _toggleLabel; private bool _muted; private bool _built;
    [RuntimeInitializeOnLoadMethod(RuntimeInitializeLoadType.AfterSceneLoad)] private static void Create(){ if(FindObjectOfType<RuntimeClassroomControls>()!=null)return; new GameObject(nameof(RuntimeClassroomControls)).AddComponent<RuntimeClassroomControls>(); }
    private void Start(){BuildSidePanel();}
    private void Update(){if(!_built)BuildSidePanel();}
    private void BuildSidePanel(){
        var camera=Camera.main; if(camera==null)return;
        if(FindObjectOfType<UnityEngine.EventSystems.EventSystem>()==null){var e=new GameObject("VRInputEventSystem");e.AddComponent<UnityEngine.EventSystems.EventSystem>();e.AddComponent<UnityEngine.EventSystems.StandaloneInputModule>();}
        var root=new GameObject("VRClassroomCornerControls"); root.transform.SetParent(camera.transform,false); root.transform.localPosition=new Vector3(.42f,-.25f,.92f); root.transform.localRotation=Quaternion.identity;
        _canvas=root.AddComponent<Canvas>(); _canvas.renderMode=RenderMode.WorldSpace; _canvas.sortingOrder=50; root.AddComponent<GraphicRaycaster>(); var cr=root.GetComponent<RectTransform>(); cr.sizeDelta=new Vector2(260,420); cr.localScale=Vector3.one*.00125f;
        _panel=Image(root.transform,"ControlPanel",new Vector2(220,350),new Color(.035f,.055f,.12f,.97f)); _panel.GetComponent<RectTransform>().anchoredPosition=new Vector2(-12,34); _panel.SetActive(false);
        Text(root.transform,"VR CLASSROOM",20,new Vector2(-12,179),Color.white); Text(root.transform,"Class controls",13,new Vector2(-12,152),new Color(.65f,.75f,.9f));
        _micLabel=Button(_panel.transform,"Microphone On",new Vector2(0,65),ToggleMicrophone,new Color(.15f,.35f,.8f)); _handLabel=Button(_panel.transform,"Raise Hand",new Vector2(0,0),RaiseHand,new Color(.05f,.48f,.55f)); Button(_panel.transform,"Whiteboard",new Vector2(0,-65),FocusWhiteboard,new Color(.18f,.25f,.42f)); Button(_panel.transform,"Leave Classroom",new Vector2(0,-130),LeaveClassroom,new Color(.65f,.12f,.16f));
        var toggle=Image(root.transform,"ControlsToggle",new Vector2(58,58),new Color(.08f,.16f,.34f,.98f)); toggle.GetComponent<RectTransform>().anchoredPosition=new Vector2(91,-166); var b=toggle.AddComponent<Button>(); b.targetGraphic=toggle.GetComponent<Image>(); b.onClick.AddListener(TogglePanel); _toggleLabel=Text(toggle.transform,"MENU",11,Vector2.zero,Color.white); _built=true;
    }
    private void TogglePanel(){if(_panel==null)return;bool show=!_panel.activeSelf;_panel.SetActive(show);if(_toggleLabel!=null)_toggleLabel.text=show?"CLOSE":"MENU";}
    private static GameObject Image(Transform parent,string name,Vector2 size,Color color){var g=new GameObject(name);g.transform.SetParent(parent,false);g.AddComponent<Image>().color=color;g.GetComponent<RectTransform>().sizeDelta=size;return g;}
    private static Text Text(Transform parent,string value,int size,Vector2 pos,Color color){var g=new GameObject("Text_"+value.Replace(" ",""));g.transform.SetParent(parent,false);var t=g.AddComponent<Text>();t.text=value;t.font=Resources.GetBuiltinResource<Font>("Arial.ttf");if(t.font==null)t.font=Resources.GetBuiltinResource<Font>("LegacyRuntime.ttf");t.fontSize=size;t.color=color;t.alignment=TextAnchor.MiddleCenter;var r=g.GetComponent<RectTransform>();r.sizeDelta=new Vector2(205,38);r.anchoredPosition=pos;return t;}
    private static Text Button(Transform parent,string value,Vector2 pos,UnityEngine.Events.UnityAction action,Color color){var g=Image(parent,"Button_"+value.Replace(" ",""),new Vector2(195,50),color);g.GetComponent<RectTransform>().anchoredPosition=pos;var b=g.AddComponent<Button>();b.targetGraphic=g.GetComponent<Image>();b.onClick.AddListener(action);return Text(g.transform,value,15,Vector2.zero,Color.white);}
    private void ToggleMicrophone(){_muted=!_muted;AgoraVoiceManager.Instance?.SetMuted(_muted);if(_micLabel!=null)_micLabel.text=_muted?"Microphone Off":"Microphone On";}
    private void RaiseHand(){FindObjectOfType<RaiseHandManager>()?.ToggleHand();if(_handLabel!=null)_handLabel.text="Hand Updated";}
    private void FocusWhiteboard(){var board=GameObject.Find("ClassroomWhiteboard");var camera=Camera.main;if(board==null||camera==null)return;var d=board.transform.position-camera.transform.position;if(d.sqrMagnitude>.01f)camera.transform.rotation=Quaternion.LookRotation(d.normalized,Vector3.up);}
    private void LeaveClassroom(){var voice=AgoraVoiceManager.Instance;if(voice!=null)voice.enabled=false;Application.Quit();}
}