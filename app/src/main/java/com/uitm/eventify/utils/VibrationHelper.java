package com.uitm.eventify.utils;

import android.content.Context;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;

/**
 * Haptic feedback utility (ICT602 Rubric Criterion 10: User Interaction — Haptics).
 * Triggers device vibration on QR attendance scan results and scheduled event reminders,
 * handling Android API differences cleanly across Android 7 (API 24) through Android 15+.
 */
public final class VibrationHelper {

    private VibrationHelper() {
    }

    /**
     * Resolves the system Vibrator service using VibratorManager on Android 12+ (API 31)
     * or legacy VIBRATOR_SERVICE on older devices.
     */
    private static Vibrator getVibrator(Context context) {
        if (context == null) return null;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            VibratorManager vm = (VibratorManager)
                    context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
            return vm != null ? vm.getDefaultVibrator() : null;
        } else {
            return (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
        }
    }

    /**
     * Single crisp 180ms pulse indicating a verified QR check-in or incoming reminder.
     */
    public static void vibrateSuccess(Context context) {
        try {
            Vibrator vibrator = getVibrator(context);
            if (vibrator == null || !vibrator.hasVibrator()) return;

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(180, VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                vibrator.vibrate(180);
            }
        } catch (Exception ignored) {
        }
    }

    /**
     * Distinct double-buzz waveform alerting the admin of an invalid or duplicate QR ticket.
     */
    public static void vibrateError(Context context) {
        try {
            Vibrator vibrator = getVibrator(context);
            if (vibrator == null || !vibrator.hasVibrator()) return;

            // Pattern: 0ms delay, 100ms buzz, 80ms pause, 100ms buzz (-1 = do not repeat)
            long[] pattern = new long[]{0, 100, 80, 100};
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1));
            } else {
                vibrator.vibrate(pattern, -1);
            }
        } catch (Exception ignored) {
        }
    }
}
