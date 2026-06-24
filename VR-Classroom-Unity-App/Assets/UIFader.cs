using System.Collections;
using UnityEngine;

[RequireComponent(typeof(CanvasGroup))]
public class UIFader : MonoBehaviour
{
    private CanvasGroup _canvasGroup;
    private CanvasGroup canvasGroup
    {
        get
        {
            if (_canvasGroup == null) _canvasGroup = GetComponent<CanvasGroup>();
            return _canvasGroup;
        }
    }
    private Coroutine currentCoroutine;

    public void FadeIn(float duration = 0.5f)
    {
        if (currentCoroutine != null) StopCoroutine(currentCoroutine);
        gameObject.SetActive(true);
        canvasGroup.interactable = true;
        canvasGroup.blocksRaycasts = true;
        currentCoroutine = StartCoroutine(FadeRoutine(1, duration));
    }

    public void FadeOut(float duration = 0.5f)
    {
        canvasGroup.interactable = false;
        canvasGroup.blocksRaycasts = false;
        if (currentCoroutine != null) StopCoroutine(currentCoroutine);
        currentCoroutine = StartCoroutine(FadeRoutine(0, duration, () => gameObject.SetActive(false)));
    }

    public void InstantSet(bool visible)
    {
        if (currentCoroutine != null) StopCoroutine(currentCoroutine);
        canvasGroup.alpha = visible ? 1 : 0;
        canvasGroup.interactable = visible;
        canvasGroup.blocksRaycasts = visible;
        gameObject.SetActive(visible);
    }

    private IEnumerator FadeRoutine(float targetAlpha, float duration, System.Action onComplete = null)
    {
        float startAlpha = canvasGroup.alpha;
        float time = 0;

        while (time < duration)
        {
            time += Time.deltaTime;
            canvasGroup.alpha = Mathf.Lerp(startAlpha, targetAlpha, time / duration);
            yield return null;
        }

        canvasGroup.alpha = targetAlpha;
        onComplete?.Invoke();
    }
}
