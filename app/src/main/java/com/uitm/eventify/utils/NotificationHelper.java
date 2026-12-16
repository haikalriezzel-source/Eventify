package com.uitm.eventify.utils;

import android.Manifest;
import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.uitm.eventify.R;
import com.uitm.eventify.activities.EventDetailActivity;
import com.uitm.eventify.activities.MainActivity;
import com.uitm.eventify.receivers.ReminderBroadcastReceiver;

/**
 * Notification & AlarmManager utility (ICT602 Mobile Feature: Local & Push Heads-Up Notifications).
 *
 * Responsibilities:
 *   1. Creates the IMPORTANCE_HIGH notification channel ("eventify_reminders") required on Android 8+.
 *   2. Displays heads-up banner notifications with sound and vibration (used by both local reminders & FCM).
 *   3. Schedules future local reminders via AlarmManager + ReminderBroadcastReceiver.
 */
public final class NotificationHelper {

    public static final String CHANNEL_ID = "eventify_reminders";
    public static final String CHANNEL_NAME = "Eventify Reminders & Alerts";
    public static final String CHANNEL_DESC = "High-priority reminders and campus announcements from Eventify";

    // Intent extras passed from AlarmManager to ReminderBroadcastReceiver
    public static final String EXTRA_TITLE = "extra_notif_title";
    public static final String EXTRA_MESSAGE = "extra_notif_message";
    public static final String EXTRA_EVENT_ID = "extra_notif_event_id";

    private NotificationHelper() {
    }

    /**
     * Registers a high-importance notification channel on Android 8.0 (API 26) and higher.
     * IMPORTANCE_HIGH ensures notifications drop down as visible heads-up banners with sound.
     */
    public static void createNotificationChannel(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (manager == null) return;

            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
            );
            channel.setDescription(CHANNEL_DESC);
            channel.enableVibration(true);
            channel.setVibrationPattern(new long[]{0, 250, 150, 250});

            Uri soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
            AudioAttributes audioAttrs = new AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .build();
            channel.setSound(soundUri, audioAttrs);

            manager.createNotificationChannel(channel);
        }
    }

    /**
     * Builds and posts a high-priority heads-up notification immediately.
     * Tapping the notification opens the relevant EventDetailActivity (or MainActivity if no eventId).
     */
    public static void showHeadsUpNotification(Context context, String title, String message, String eventId) {
        createNotificationChannel(context);

        // Android 13+ (API 33) requires runtime POST_NOTIFICATIONS permission
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                return;
            }
        }

        // Prepare destination Activity when user taps the notification
        Intent tapIntent;
        if (eventId != null && !eventId.isEmpty()) {
            tapIntent = new Intent(context, EventDetailActivity.class);
            tapIntent.putExtra(EventDetailActivity.EXTRA_EVENT_ID, eventId);
        } else {
            tapIntent = new Intent(context, MainActivity.class);
        }
        tapIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);

        // Unique positive requestCode so multiple notifications don't overwrite each other
        int requestCode = (int) (System.currentTimeMillis() & 0x7FFFFFFF);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                context,
                requestCode,
                tapIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Uri soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_ticket)
                .setColor(ContextCompat.getColor(context, R.color.uitm_purple))
                .setContentTitle(title != null ? title : context.getString(R.string.app_name))
                .setContentText(message != null ? message : "You have an upcoming UiTM Shah Alam event!")
                .setStyle(new NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setSound(soundUri)
                .setVibrate(new long[]{0, 250, 150, 250})
                .setAutoCancel(true)
                .setContentIntent(pendingIntent);

        NotificationManagerCompat.from(context).notify(requestCode, builder.build());
    }

    /**
     * Schedules a future local reminder using AlarmManager.
     * Fires ReminderBroadcastReceiver at triggerAtMillis, even if the phone screen is off.
     */
    public static void scheduleEventReminder(Context context, long triggerAtMillis,
                                             String eventId, String eventTitle, String venueName) {
        createNotificationChannel(context);
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) return;

        Intent intent = new Intent(context, ReminderBroadcastReceiver.class);
        intent.putExtra(EXTRA_TITLE, "Event Reminder: " + eventTitle);
        intent.putExtra(EXTRA_MESSAGE, "Don't forget! " + eventTitle + " at " + venueName + " (UiTM Shah Alam).");
        intent.putExtra(EXTRA_EVENT_ID, eventId);

        // Using eventId hash ensures re-scheduling a reminder for the same event updates the old alarm
        int requestCode = eventId != null ? Math.abs(eventId.hashCode()) : (int) System.currentTimeMillis();
        PendingIntent pendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        // Safely check Android 12+ exact alarm permission with graceful fallback to inexact alarm
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent);
                } else {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent);
                }
            } else {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent);
            }
        } catch (SecurityException e) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent);
        }
    }
}
