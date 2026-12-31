package com.uitm.eventify.activities;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.ChipGroup;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;
import com.uitm.eventify.R;
import com.uitm.eventify.adapters.AttendeeAdapter;
import com.uitm.eventify.models.Registration;
import com.uitm.eventify.utils.FirebaseHelper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Admin Attendee Roster Activity (activity_attendee_list.xml).
 *
 * Subscribes in real time to /registrations/<eventId> to display every student who booked
 * the selected campus event, along with live Total Registered vs. Attended summary counts.
 */
public class AttendeeListActivity extends AppCompatActivity {

    public static final String EXTRA_EVENT_ID = "extra_event_id";
    public static final String EXTRA_EVENT_TITLE = "extra_event_title";

    private TextView tvTotalRegistered, tvTotalAttended, tvEmpty;
    private ProgressBar pbAttendees;
    private AttendeeAdapter adapter;

    // Full live attendee list & currently selected status filter ("All" | "Attended" | "Registered")
    private final List<Registration> allAttendees = new ArrayList<>();
    private String selectedFilter = "All";

    private DatabaseReference attendeesRef;
    private ValueEventListener attendeesListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_attendee_list);

        String eventId = getIntent().getStringExtra(EXTRA_EVENT_ID);
        String eventTitle = getIntent().getStringExtra(EXTRA_EVENT_TITLE);

        if (TextUtils.isEmpty(eventId)) {
            Toast.makeText(this, "Event not found.", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        ImageButton btnBack = findViewById(R.id.btnAttendeeBack);
        TextView tvEventTitle = findViewById(R.id.tvAttendeeEventTitle);
        tvTotalRegistered = findViewById(R.id.tvTotalRegistered);
        tvTotalAttended = findViewById(R.id.tvTotalAttended);
        tvEmpty = findViewById(R.id.tvAttendeesEmpty);
        pbAttendees = findViewById(R.id.pbAttendees);
        RecyclerView rvAttendees = findViewById(R.id.rvAttendees);
        ChipGroup chipGroupFilter = findViewById(R.id.chipGroupAttendeeFilter);

        btnBack.setOnClickListener(v -> finish());
        tvEventTitle.setText(!TextUtils.isEmpty(eventTitle) ? eventTitle : "Campus Event");

        adapter = new AttendeeAdapter();
        rvAttendees.setLayoutManager(new LinearLayoutManager(this));
        rvAttendees.setAdapter(adapter);

        // Filter attendees live when Admin taps All / Attended / Registered chips
        chipGroupFilter.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                selectedFilter = "All";
            } else {
                int checkedId = checkedIds.get(0);
                if (checkedId == R.id.chipAttendeeAttended) {
                    selectedFilter = "Attended";
                } else if (checkedId == R.id.chipAttendeeRegistered) {
                    selectedFilter = "Registered";
                } else {
                    selectedFilter = "All";
                }
            }
            applyFilter();
        });

        subscribeAttendees(eventId);
    }

    /**
     * Listens to /registrations/<eventId> so new registrations and QR check-ins update
     * both the attendee list and the top Registered / Attended counters live.
     */
    private void subscribeAttendees(String eventId) {
        pbAttendees.setVisibility(View.VISIBLE);
        attendeesRef = FirebaseHelper.getEventRegistrationsRef(eventId);
        attendeesListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                pbAttendees.setVisibility(View.GONE);
                List<Registration> list = new ArrayList<>();
                int attendedCount = 0;

                for (DataSnapshot child : snapshot.getChildren()) {
                    Registration reg = child.getValue(Registration.class);
                    if (reg != null) {
                        list.add(reg);
                        if (reg.isAttended()) {
                            attendedCount++;
                        }
                    }
                }

                // Display most recently registered students at the top
                Collections.sort(list, (a, b) -> Long.compare(b.getRegisteredAt(), a.getRegisteredAt()));
                allAttendees.clear();
                allAttendees.addAll(list);
                tvTotalRegistered.setText(String.valueOf(list.size()));
                tvTotalAttended.setText(String.valueOf(attendedCount));
                applyFilter();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                pbAttendees.setVisibility(View.GONE);
                Toast.makeText(AttendeeListActivity.this,
                        "Failed to load attendees.", Toast.LENGTH_SHORT).show();
            }
        };
        attendeesRef.addValueEventListener(attendeesListener);
    }

    /** Filters allAttendees by the selected status chip (All / Attended / Registered). */
    private void applyFilter() {
        List<Registration> filtered = new ArrayList<>();
        for (Registration reg : allAttendees) {
            if ("Attended".equals(selectedFilter)) {
                if (reg.isAttended()) filtered.add(reg);
            } else if ("Registered".equals(selectedFilter)) {
                if (!reg.isAttended()) filtered.add(reg);
            } else {
                filtered.add(reg);
            }
        }
        adapter.setAttendees(filtered);

        if (filtered.isEmpty()) {
            if ("Attended".equals(selectedFilter)) {
                tvEmpty.setText("No students have checked in (Attended) yet.");
            } else if ("Registered".equals(selectedFilter)) {
                tvEmpty.setText(allAttendees.isEmpty()
                        ? "No students have registered for this event yet."
                        : "All registered students have already attended!");
            } else {
                tvEmpty.setText("No students have registered for this event yet.");
            }
            tvEmpty.setVisibility(View.VISIBLE);
        } else {
            tvEmpty.setVisibility(View.GONE);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (attendeesRef != null && attendeesListener != null) {
            attendeesRef.removeEventListener(attendeesListener);
        }
    }
}
