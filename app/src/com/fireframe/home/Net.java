package com.fireframe.home;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;

// Whether the TV is online, as Fire OS itself judges it: connected to a network, and that network reaching the
// internet (Android's own check, the one that puts "No internet" under Wi-Fi in Fire TV's settings).
final class Net {
    private Net() {}

    static final int ONLINE = 0, NO_INTERNET = 1, OFFLINE = 2;

    static int state(Context c) {
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            Network n = cm.getActiveNetwork();
            if (n == null) return OFFLINE;
            NetworkCapabilities nc = cm.getNetworkCapabilities(n);
            if (nc == null) return OFFLINE;
            return nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) ? ONLINE : NO_INTERNET;
        } catch (Exception e) {
            return ONLINE; // can't tell: better no warning than a wrong one
        }
    }

    // What the status capsule and the Wi-Fi tile say; null when all is well.
    static String label(int state) {
        return state == OFFLINE ? "Not Connected" : state == NO_INTERNET ? "No Internet" : null;
    }

    // Calls back on the main thread whenever the state may have changed. Returns the callback, to unwatch with.
    static ConnectivityManager.NetworkCallback watch(Context c, final Runnable changed) {
        final Handler main = new Handler(Looper.getMainLooper());
        ConnectivityManager.NetworkCallback cb = new ConnectivityManager.NetworkCallback() {
            @Override public void onAvailable(Network n) { main.post(changed); }
            @Override public void onLost(Network n) { main.post(changed); }
            @Override public void onCapabilitiesChanged(Network n, NetworkCapabilities nc) { main.post(changed); }
        };
        try {
            ((ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE)).registerDefaultNetworkCallback(cb);
            return cb;
        } catch (Exception e) {
            return null;
        }
    }

    static void unwatch(Context c, ConnectivityManager.NetworkCallback cb) {
        if (cb == null) return;
        try {
            ((ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE)).unregisterNetworkCallback(cb);
        } catch (Exception ignored) {
            // already gone
        }
    }
}
