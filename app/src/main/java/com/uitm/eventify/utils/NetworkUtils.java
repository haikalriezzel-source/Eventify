package com.uitm.eventify.utils;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.widget.Toast;

import com.uitm.eventify.R;

/**
 * Connectivity utility (ICT602 Mobile Feature: Connectivity).
 * Uses Android's ConnectivityManager and NetworkCapabilities to verify whether the device
 * currently has an active Wi-Fi, Cellular, or Ethernet connection before calling Firebase.
 */
public final class NetworkUtils {

    private NetworkUtils() {
    }

    /**
     * Returns true if the device currently has an active network transport.
     */
    public static boolean isConnected(Context context) {
        if (context == null) return false;
        ConnectivityManager cm = (ConnectivityManager)
                context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return false;

        Network activeNetwork = cm.getActiveNetwork();
        if (activeNetwork == null) return false;

        NetworkCapabilities caps = cm.getNetworkCapabilities(activeNetwork);
        if (caps == null) return false;

        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                || caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET);
    }

    /**
     * Guard helper used before network actions (Login, Register, Save Event, Scan QR).
     * Returns true if online; otherwise shows an offline warning Toast and returns false.
     */
    public static boolean requireNetworkOrToast(Context context) {
        if (isConnected(context)) {
            return true;
        }
        if (context != null) {
            Toast.makeText(context, R.string.no_internet_toast, Toast.LENGTH_SHORT).show();
        }
        return false;
    }
}
