using UnityEngine;

public class SideNavManager : MonoBehaviour
{
    private RectTransform rectTransform;
    private bool isOpen = false;
    private Vector2 closedPosition;
    private Vector2 openPosition;

    [SerializeField] private float slideDuration = 0.3f;
    [SerializeField] private float width = 250f;

    void Awake()
    {
        rectTransform = GetComponent<RectTransform>();
        openPosition = rectTransform.anchoredPosition;
        closedPosition = openPosition + new Vector2(-width, 0);
        rectTransform.anchoredPosition = closedPosition;
    }

    public void ToggleNav()
    {
        isOpen = !isOpen;
        StopAllCoroutines();
        StartCoroutine(SlideRoutine(isOpen ? openPosition : closedPosition));
    }

    private System.Collections.IEnumerator SlideRoutine(Vector2 targetPos)
    {
        Vector2 startPos = rectTransform.anchoredPosition;
        float time = 0;
        while (time < slideDuration)
        {
            time += Time.deltaTime;
            rectTransform.anchoredPosition = Vector2.Lerp(startPos, targetPos, time / slideDuration);
            yield return null;
        }
        rectTransform.anchoredPosition = targetPos;
    }
}
