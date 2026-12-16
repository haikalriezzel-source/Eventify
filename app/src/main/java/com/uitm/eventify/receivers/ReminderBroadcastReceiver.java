package com.uitm.eventify.receivers;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.uitm.eventify.utils.NotificationHelper;
import com.uitm.eventify.utils.VibrationHelper;

/**
 * BroadcastReceiver triggered by Android's AlarmManager when a scheduled local event reminder fires.
 *
 * Registered in AndroidManifest.xml.
 * Flow: MyEventsFragment -> NotificationHelper.scheduleEventReminder() -> AlarmManager
 *       -> ReminderBroadcastReceiver.onReceive() -> Haptic vibration + Heads-Up Notification.
 */
public class ReminderBroadcastReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) return;

        // Extract event notification details attached when the alarm was scheduled
        String title = intent.getStringExtra(NotificationHelper.EXTRA_TITLE);
        String message = intent.getStringExtra(NotificationHelper.EXTRA_MESSAGE);
        String eventId = intent.getStringExtra(NotificationHelper.EXTRA_EVENT_ID);

        // Trigger a short haptic vibration and show the high-priority heads-up notification
        VibrationHelper.vibrateSuccess(context);
        NotificationHelper.showHeadsUpNotification(context, title, message, eventId);
    }
}
