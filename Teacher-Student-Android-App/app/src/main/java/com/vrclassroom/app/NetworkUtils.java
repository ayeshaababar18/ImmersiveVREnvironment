package com.vrclassroom.app;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;

final class NetworkUtils {
    private NetworkUtils() {
    }

    static boolean isOnline(Context context) {
        ConnectivityManager manager = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (manager == null) {
            return false;
        }

        NetworkInfo activeNetwork = manager.getActiveNetworkInfo();
        return activeNetwork != null && activeNetwork.isConnected();
    }
}
