using UnityEngine;
using UnityEngine.EventSystems;

public class HoverScale : MonoBehaviour, IPointerEnterHandler, IPointerExitHandler, IPointerDownHandler, IPointerUpHandler
{
    [SerializeField] private float hoverScale = 1.05f;
    [SerializeField] private float pressScale = 0.95f;
    [SerializeField] private float transitionSpeed = 10f;

    private Vector3 targetScale;
    private Vector3 initialScale;

    void Awake()
    {
        initialScale = transform.localScale;
        targetScale = initialScale;
    }

    void Update()
    {
        transform.localScale = Vector3.Lerp(transform.localScale, targetScale, Time.deltaTime * transitionSpeed);
    }

    public void OnPointerEnter(PointerEventData eventData) => targetScale = initialScale * hoverScale;

    public void OnPointerExit(PointerEventData eventData) => targetScale = initialScale;

    public void OnPointerDown(PointerEventData eventData) => targetScale = initialScale * pressScale;

    public void OnPointerUp(PointerEventData eventData) => targetScale = initialScale * hoverScale;

    void OnDisable()
    {
        transform.localScale = initialScale;
        targetScale = initialScale;
    }
}
