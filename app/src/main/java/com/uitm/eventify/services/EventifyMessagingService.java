package com.uitm.eventify.services;

import android.util.Log;

import androidx.annotation.NonNull;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;
import com.uitm.eventify.utils.NotificationHelper;

import java.util.Map;

/**
 * Firebase Cloud Messaging (FCM) background service for receiving remote push notifications
 * sent from Firebase Console (e.g., campus-wide event announcements).
 *
 * Registered in AndroidManifest.xml with intent-filter: com.google.firebase.MESSAGING_EVENT.
 * By overriding onMessageReceived(), notifications display as heads-up banners even when
 * the app is currently open in the foreground.
 */
public class EventifyMessagingService extends FirebaseMessagingService {

    private static final String TAG = "EventifyFCM";

    /**
     * Called automatically by Firebase when a push message arrives while the app is running
     * (or for data-only payloads in the background).
     */
    @Override
    public void onMessageReceived(@NonNull RemoteMessage remoteMessage) {
        super.onMessageReceived(remoteMessage);

        // Default fallback title and message
        String title = "Eventify UiTM Shah Alam";
        String body = "Check out the latest campus event update!";
        String eventId = null;

        // 1. Read standard Notification payload sent from Firebase Console Messaging Composer
        if (remoteMessage.getNotification() != null) {
            if (remoteMessage.getNotification().getTitle() != null) {
                title = remoteMessage.getNotification().getTitle();
            }
            if (remoteMessage.getNotification().getBody() != null) {
                body = remoteMessage.getNotification().getBody();
            }
        }

        // 2. Also read optional custom key-value data payload (allows deep-linking to an eventId)
        Map<String, String> data = remoteMessage.getData();
        if (data != null && !data.isEmpty()) {
            if (data.containsKey("title")) title = data.get("title");
            if (data.containsKey("body")) body = data.get("body");
            if (data.containsKey("eventId")) eventId = data.get("eventId");
        }

        // Display as a high-importance heads-up notification with sound & vibration
        NotificationHelper.showHeadsUpNotification(getApplicationContext(), title, body, eventId);
    }

    /**
     * Called whenever Firebase assigns or refreshes this device's unique FCM registration token.
     * Useful if targeting this specific device during testing in Firebase Console.
     */
    @Override
    public void onNewToken(@NonNull String token) {
        super.onNewToken(token);
        Log.d(TAG, "Refreshed FCM token: " + token);
    }
}
