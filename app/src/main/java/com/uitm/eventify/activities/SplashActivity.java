package com.uitm.eventify.activities;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseUser;
import com.uitm.eventify.R;
import com.uitm.eventify.utils.FirebaseHelper;
import com.uitm.eventify.utils.NotificationHelper;

/**
 * App Launcher / Splash Screen Activity (activity_splash.xml).
 *
 * Displays the Eventify UiTM Shah Alam logo and tagline for 1.4 seconds,
 * initializes the high-priority notification channel, and automatically routes the user:
 *   - Already signed in -> MainActivity (Home screen)
 *   - Not signed in     -> LoginActivity
 */
public class SplashActivity extends AppCompatActivity {

    // Duration to display the branded splash screen before redirecting (in milliseconds)
    private static final long SPLASH_DELAY_MS = 1400L;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);

        // Ensure the Android 8+ high-importance notification channel exists right at startup
        NotificationHelper.createNotificationChannel(this);

        // Schedule auto-redirect on the main UI thread after SPLASH_DELAY_MS
        new Handler(Looper.getMainLooper()).postDelayed(this::navigateNext, SPLASH_DELAY_MS);
    }

    /** Checks Firebase Authentication session state and navigates to the appropriate Activity. */
    private void navigateNext() {
        if (isFinishing() || isDestroyed()) return;

        FirebaseUser currentUser = null;
        try {
            currentUser = FirebaseHelper.getCurrentUser();
        } catch (IllegalStateException ignored) {
            // Safely handle missing google-services.json during initial setup
        }

        Intent intent;
        if (currentUser != null) {
            intent = new Intent(this, MainActivity.class);
        } else {
            intent = new Intent(this, LoginActivity.class);
        }
        startActivity(intent);
        // Finish SplashActivity so pressing Back never returns to the splash screen
        finish();
    }
}
