using System.Collections;
using UnityEngine;

public class ToastSlider : MonoBehaviour
{
    private RectTransform rectTransform;
    private Vector3 hiddenPosition;
    private Vector3 visiblePosition;
    private Coroutine currentCoroutine;

    [SerializeField] private float slideDistance = 200f;
    [SerializeField] private float duration = 0.5f;

    void Awake()
    {
        rectTransform = GetComponent<RectTransform>();
        visiblePosition = rectTransform.localPosition;
        hiddenPosition = visiblePosition + Vector3.down * slideDistance;
        rectTransform.localPosition = hiddenPosition;
    }

    public void SlideIn()
    {
        if (currentCoroutine != null) StopCoroutine(currentCoroutine);
        gameObject.SetActive(true);
        currentCoroutine = StartCoroutine(SlideRoutine(visiblePosition));
    }

    public void SlideOut()
    {
        if (currentCoroutine != null) StopCoroutine(currentCoroutine);
        currentCoroutine = StartCoroutine(SlideRoutine(hiddenPosition, () => gameObject.SetActive(false)));
    }

    private IEnumerator SlideRoutine(Vector3 targetPosition, System.Action onComplete = null)
    {
        Vector3 startPosition = rectTransform.localPosition;
        float time = 0;

        while (time < duration)
        {
            time += Time.deltaTime;
            rectTransform.localPosition = Vector3.Lerp(startPosition, targetPosition, time / duration);
            yield return null;
        }

        rectTransform.localPosition = targetPosition;
        onComplete?.Invoke();
    }
}
