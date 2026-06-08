package com.vrclassroom.app;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.Nullable;

/**
 * ConnectionManager
 *
 * Lightweight connection helper that can be used by Activities while they are
 * in the foreground to perform simple reconnect attempts. This implementation
 * is intentionally minimal: a fuller implementation would attach Firebase
 * listeners and rehydrate state on reconnect.
 */
public class ConnectionManager {

    private static ConnectionManager instance;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable retryRunnable;
    private int attempt = 0;

    private ConnectionManager() {}

    public static synchronized ConnectionManager getInstance() {
        if (instance == null) instance = new ConnectionManager();
        return instance;
    }

    public void startMonitoring(@Nullable Runnable onReconnectAttempt) {
        stopMonitoring();
        attempt = 0;
        retryRunnable = new RetryRunnable(onReconnectAttempt);
        handler.post(retryRunnable);
    }

    public void stopMonitoring() {
        if (retryRunnable != null) handler.removeCallbacks(retryRunnable);
        retryRunnable = null;
        attempt = 0;
    }

    private class RetryRunnable implements Runnable {
        private final Runnable callback;

        RetryRunnable(Runnable callback) { this.callback = callback; }

        @Override
        public void run() {
            attempt++;
            if (callback != null) callback.run();

            // Exponential backoff up to a limit (in milliseconds)
            long delay = Math.min(30000, (long) Math.pow(2, Math.min(attempt, 6)) * 1000);
            handler.postDelayed(this, delay);
        }
    }
}
