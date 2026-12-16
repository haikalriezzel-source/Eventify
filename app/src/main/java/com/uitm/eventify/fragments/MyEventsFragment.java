package com.uitm.eventify.fragments;

import android.app.TimePickerDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.MutableData;
import com.google.firebase.database.Transaction;
import com.google.firebase.database.ValueEventListener;
import com.uitm.eventify.R;
import com.uitm.eventify.activities.EventDetailActivity;
import com.uitm.eventify.activities.QrTicketActivity;
import com.uitm.eventify.adapters.MyRegistrationAdapter;
import com.uitm.eventify.models.Registration;
import com.uitm.eventify.utils.FirebaseHelper;
import com.uitm.eventify.utils.NetworkUtils;
import com.uitm.eventify.utils.NotificationHelper;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * My Events Tab — Student Bookings, QR Tickets & Local Reminders (fragment_my_events.xml).
 *
 * How data is loaded:
 *   1. Listens to /userRegistrations/<uid> to know which eventIds this student has joined.
 *   2. Attaches a real-time listener to each /registrations/<eventId>/<uid> node so that
 *      whenever an Admin scans the student's QR code, the status badge flips from "Registered"
 *      to "Attended" immediately on screen.
 *   3. Provides quick actions: View QR Ticket, Set Reminder (AlarmManager), and Cancel Registration.
 */
public class MyEventsFragment extends Fragment implements MyRegistrationAdapter.OnRegistrationActionListener {

    private RecyclerView rvMyEvents;
    private ProgressBar pbMyEvents;
    private LinearLayout layoutEmpty;
    private MyRegistrationAdapter adapter;

    private String currentUid;
    private DatabaseReference userRegsRef;
    private ValueEventListener userRegsListener;

    // Tracks loaded Registration objects and active per-event listeners so we can detach cleanly
    private final Map<String, Registration> registrationMap = new HashMap<>();
    private final Map<String, ValueEventListener> perEventListeners = new HashMap<>();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_my_events, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        rvMyEvents = view.findViewById(R.id.rvMyEvents);
        pbMyEvents = view.findViewById(R.id.pbMyEvents);
        layoutEmpty = view.findViewById(R.id.layoutMyEventsEmpty);

        adapter = new MyRegistrationAdapter(this);
        rvMyEvents.setLayoutManager(new LinearLayoutManager(getContext()));
        rvMyEvents.setAdapter(adapter);

        currentUid = FirebaseHelper.getCurrentUid();
        if (currentUid != null) {
            subscribeUserRegistrations();
        }
    }

    /**
     * Watches the student's index node /userRegistrations/<uid> to discover all joined events.
     */
    private void subscribeUserRegistrations() {
        pbMyEvents.setVisibility(View.VISIBLE);
        userRegsRef = FirebaseHelper.getUserRegistrationsRef(currentUid);
        userRegsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isAdded()) return;
                clearPerEventListeners();
                registrationMap.clear();

                if (!snapshot.exists() || snapshot.getChildrenCount() == 0) {
                    pbMyEvents.setVisibility(View.GONE);
                    refreshList();
                    return;
                }

                // For every eventId listed under userRegistrations, attach a live Registration listener
                for (DataSnapshot child : snapshot.getChildren()) {
                    String eventId = child.getKey();
                    if (eventId != null) {
                        listenToSingleRegistration(eventId);
                    }
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                if (!isAdded()) return;
                pbMyEvents.setVisibility(View.GONE);
                Toast.makeText(getContext(), "Failed to load your events.", Toast.LENGTH_SHORT).show();
            }
        };
        userRegsRef.addValueEventListener(userRegsListener);
    }

    /**
     * Listens to /registrations/<eventId>/<currentUid> for live attendance status updates.
     */
    private void listenToSingleRegistration(String eventId) {
        DatabaseReference ref = FirebaseHelper.getRegistrationRef(eventId, currentUid);
        ValueEventListener listener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isAdded()) return;
                pbMyEvents.setVisibility(View.GONE);
                Registration reg = snapshot.getValue(Registration.class);
                if (reg != null) {
                    registrationMap.put(eventId, reg);
                } else {
                    registrationMap.remove(eventId);
                }
                refreshList();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                if (isAdded()) pbMyEvents.setVisibility(View.GONE);
            }
        };
        perEventListeners.put(eventId, listener);
        ref.addValueEventListener(listener);
    }

    /** Sorts registrations newest-first and refreshes the RecyclerView & empty state. */
    private void refreshList() {
        List<Registration> list = new ArrayList<>(registrationMap.values());
        Collections.sort(list, (a, b) -> Long.compare(b.getRegisteredAt(), a.getRegisteredAt()));
        adapter.setRegistrations(list);
        layoutEmpty.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
    }

    // --- Adapter Button Callbacks ---

    /** Opens QrTicketActivity showing the student's ZXing-generated QR attendance ticket. */
    @Override
    public void onViewQr(Registration registration) {
        if (getContext() == null) return;
        Intent intent = new Intent(getContext(), QrTicketActivity.class);
        intent.putExtra(QrTicketActivity.EXTRA_EVENT_ID, registration.getEventId());
        startActivity(intent);
    }

    /** Tapping the card opens the full EventDetailActivity. */
    @Override
    public void onOpenDetail(Registration registration) {
        if (getContext() == null) return;
        Intent intent = new Intent(getContext(), EventDetailActivity.class);
        intent.putExtra(EventDetailActivity.EXTRA_EVENT_ID, registration.getEventId());
        startActivity(intent);
    }

    /**
     * Opens an AlertDialog allowing either:
     *   - Quick 10-second test reminder (ideal for live presentation demos!)
     *   - Exact time selection via TimePickerDialog
     * Both schedule a local AlarmManager reminder via NotificationHelper.
     */
    @Override
    public void onSetReminder(Registration registration) {
        if (getContext() == null) return;
        String[] options = new String[]{
                "Test Reminder in 10 Seconds",
                "Pick Exact Reminder Time"
        };
        new AlertDialog.Builder(getContext())
                .setTitle("Schedule Event Reminder")
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        long triggerAt = System.currentTimeMillis() + 10_000L;
                        NotificationHelper.scheduleEventReminder(
                                getContext(),
                                triggerAt,
                                registration.getEventId(),
                                registration.getEventTitle(),
                                registration.getVenueName());
                        Toast.makeText(getContext(),
                                "Reminder set! Heads-up notification in 10 seconds.",
                                Toast.LENGTH_LONG).show();
                    } else {
                        showTimePickerForReminder(registration);
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    /** Lets the user choose an exact hour & minute for the local heads-up reminder. */
    private void showTimePickerForReminder(Registration registration) {
        if (getContext() == null) return;
        Calendar now = Calendar.getInstance();
        TimePickerDialog picker = new TimePickerDialog(
                getContext(),
                (view, hourOfDay, minute) -> {
                    Calendar target = Calendar.getInstance();
                    target.set(Calendar.HOUR_OF_DAY, hourOfDay);
                    target.set(Calendar.MINUTE, minute);
                    target.set(Calendar.SECOND, 0);
                    target.set(Calendar.MILLISECOND, 0);

                    // If selected time already passed today, schedule it for tomorrow
                    if (target.getTimeInMillis() <= System.currentTimeMillis()) {
                        target.add(Calendar.DAY_OF_YEAR, 1);
                    }

                    NotificationHelper.scheduleEventReminder(
                            getContext(),
                            target.getTimeInMillis(),
                            registration.getEventId(),
                            registration.getEventTitle(),
                            registration.getVenueName());

                    String formatted = String.format(Locale.getDefault(), "%02d:%02d", hourOfDay, minute);
                    Toast.makeText(getContext(),
                            "Reminder scheduled for " + formatted + "!",
                            Toast.LENGTH_LONG).show();
                },
                now.get(Calendar.HOUR_OF_DAY),
                now.get(Calendar.MINUTE),
                true
        );
        picker.show();
    }

    /** Prompts with a confirmation AlertDialog before cancelling a student's booking. */
    @Override
    public void onCancelRegistration(Registration registration) {
        if (getContext() == null) return;
        if (!NetworkUtils.requireNetworkOrToast(getContext())) return;

        new AlertDialog.Builder(getContext())
                .setTitle("Cancel Registration")
                .setMessage("Remove your booking for \"" + registration.getEventTitle() + "\"?")
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton("Yes, Cancel", (d, which) -> deleteRegistration(registration))
                .show();
    }

    /**
     * Deletes the registration from both /registrations and /userRegistrations, then safely
     * decrements the event's registeredCount via a Firebase Transaction.
     */
    private void deleteRegistration(Registration registration) {
        String eventId = registration.getEventId();
        FirebaseHelper.getRegistrationRef(eventId, currentUid).removeValue();
        FirebaseHelper.getUserRegistrationsRef(currentUid).child(eventId).removeValue()
                .addOnSuccessListener(unused -> {
                    FirebaseHelper.getEventRef(eventId).child("registeredCount")
                            .runTransaction(new Transaction.Handler() {
                                @NonNull
                                @Override
                                public Transaction.Result doTransaction(@NonNull MutableData currentData) {
                                    Integer count = currentData.getValue(Integer.class);
                                    currentData.setValue(Math.max(0, (count != null ? count : 1) - 1));
                                    return Transaction.success(currentData);
                                }

                                @Override
                                public void onComplete(@Nullable DatabaseError error, boolean committed,
                                                       @Nullable DataSnapshot currentData) {
                                    if (isAdded()) {
                                        Toast.makeText(getContext(),
                                                "Registration cancelled.", Toast.LENGTH_SHORT).show();
                                    }
                                }
                            });
                })
                .addOnFailureListener(e -> {
                    if (isAdded()) {
                        Toast.makeText(getContext(),
                                "Failed to cancel: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                });
    }

    /** Detaches all per-event registration listeners to avoid duplicate callbacks or memory leaks. */
    private void clearPerEventListeners() {
        for (Map.Entry<String, ValueEventListener> entry : perEventListeners.entrySet()) {
            FirebaseHelper.getRegistrationRef(entry.getKey(), currentUid)
                    .removeEventListener(entry.getValue());
        }
        perEventListeners.clear();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        clearPerEventListeners();
        if (userRegsRef != null && userRegsListener != null) {
            userRegsRef.removeEventListener(userRegsListener);
        }
    }
}
