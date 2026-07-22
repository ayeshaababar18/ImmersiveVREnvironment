using UnityEngine;
using System.Collections.Generic;

public class UnityMainThreadDispatcher : MonoBehaviour
{
	private static readonly Queue<System.Action> _executionQueue = new Queue<System.Action>();
	private static UnityMainThreadDispatcher _instance = null;

	public static UnityMainThreadDispatcher Instance()
	{
		if (_instance == null)
		{
			GameObject go = new GameObject("UnityMainThreadDispatcher");
			_instance = go.AddComponent<UnityMainThreadDispatcher>();
			DontDestroyOnLoad(go);
		}
		return _instance;
	}


	public void Enqueue_Internal(System.Action action)
	{
		lock (_executionQueue) { _executionQueue.Enqueue(action); }
	}

	/// <summary>
	/// Instance enqueue — kept for backward compatibility.
	/// New callers should prefer the static UnityMainThreadDispatcher.Enqueue(action).
	/// </summary>
	public void Enqueue(System.Action action)
	{
		lock (_executionQueue) { _executionQueue.Enqueue(action); }
	}

	void Update()
	{
		lock (_executionQueue)
		{
			while (_executionQueue.Count > 0) _executionQueue.Dequeue().Invoke();
		}
	}
}