package com.uitm.eventify.activities;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.MenuItem;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;
import com.uitm.eventify.R;
import com.uitm.eventify.fragments.AdminManageFragment;
import com.uitm.eventify.fragments.HomeFragment;
import com.uitm.eventify.fragments.MapFragment;
import com.uitm.eventify.fragments.MyEventsFragment;
import com.uitm.eventify.fragments.ProfileFragment;
import com.uitm.eventify.utils.FirebaseHelper;
import com.uitm.eventify.utils.NotificationHelper;

/**
 * Main Navigation Host Activity (activity_main.xml).
 *
 * Hosts the BottomNavigationView and swaps between up to 5 top-level Fragments:
 *   1. Home      (HomeFragment)        — Event Discovery Feed
 *   2. Map       (MapFragment)         — Interactive UiTM Shah Alam Google Map
 *   3. My Events (MyEventsFragment)    — Registered Bookings, QR Tickets & Reminders
 *   4. Manage    (AdminManageFragment) — Dynamically shown ONLY when /users/<uid>/role == "admin"
 *   5. Profile   (ProfileFragment)     — User Profile, Stats & Logout
 *
 * Also requests Android 13+ (API 33) POST_NOTIFICATIONS runtime permission at startup so
 * scheduled reminders and FCM push notifications appear reliably.
 */
public class MainActivity extends AppCompatActivity {

    private BottomNavigationView bottomNavigation;
    // Tracks active tab ID to avoid reloading the same Fragment when user taps the current tab again
    private int currentTabId = -1;
    private DatabaseReference roleRef;
    private ValueEventListener roleListener;

    /** Launcher for Android 13+ runtime Notification permission request. */
    private final ActivityResultLauncher<String> notificationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                // Handled gracefully; reminders still work if user later grants permission
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Session guard: redirect unauthenticated users immediately back to LoginActivity
        FirebaseUser currentUser = FirebaseHelper.getCurrentUser();
        if (currentUser == null) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }

        setContentView(R.layout.activity_main);
        NotificationHelper.createNotificationChannel(this);
        requestNotificationPermissionIfNeeded();

        // Setup BottomNavigationView tab selection
        bottomNavigation = findViewById(R.id.bottomNavigation);
        bottomNavigation.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == currentTabId) {
                return true;
            }
            return switchToTab(itemId);
        });

        // Listen to user's role in Firebase Realtime Database to show/hide the Admin Manage tab live
        observeUserRole(currentUser.getUid());

        // Select Home tab by default on initial launch
        if (savedInstanceState == null) {
            bottomNavigation.setSelectedItemId(R.id.nav_home);
        }
    }

    /** Prompts for POST_NOTIFICATIONS permission on Android 13 (TIRAMISU) and above. */
    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
            }
        }
    }

    /**
     * Watches /users/<uid>/role in real time to enforce strict Role-Based Access Control (RBAC):
     *   - Admins see Manage tab (CRUD, Attendees, QR Scanner) and do NOT see Student My Events tab.
     *   - Students see My Events tab (QR Tickets, Reminders) and do NOT see Admin Manage tab.
     */
    private void observeUserRole(String uid) {
        roleRef = FirebaseHelper.getUserRef(uid).child("role");
        roleListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                String role = snapshot.getValue(String.class);
                boolean isAdmin = "admin".equalsIgnoreCase(role);
                MenuItem manageItem = bottomNavigation.getMenu().findItem(R.id.nav_manage);
                MenuItem myEventsItem = bottomNavigation.getMenu().findItem(R.id.nav_my_events);
                if (manageItem != null) {
                    manageItem.setVisible(isAdmin);
                }
                if (myEventsItem != null) {
                    myEventsItem.setVisible(!isAdmin);
                }
                if (!isAdmin && currentTabId == R.id.nav_manage) {
                    bottomNavigation.setSelectedItemId(R.id.nav_home);
                } else if (isAdmin && currentTabId == R.id.nav_my_events) {
                    bottomNavigation.setSelectedItemId(R.id.nav_manage);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
            }
        };
        roleRef.addValueEventListener(roleListener);
    }

    /** Swaps the active Fragment inside fragmentContainer based on the tapped bottom nav item. */
    private boolean switchToTab(int itemId) {
        Fragment target;
        if (itemId == R.id.nav_home) {
            target = new HomeFragment();
        } else if (itemId == R.id.nav_map) {
            target = new MapFragment();
        } else if (itemId == R.id.nav_my_events) {
            target = new MyEventsFragment();
        } else if (itemId == R.id.nav_manage) {
            target = new AdminManageFragment();
        } else if (itemId == R.id.nav_profile) {
            target = new ProfileFragment();
        } else {
            return false;
        }

        currentTabId = itemId;
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragmentContainer, target)
                .commit();
        return true;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (roleRef != null && roleListener != null) {
            roleRef.removeEventListener(roleListener);
        }
    }
}
