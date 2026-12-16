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

        btnBack.setOnClickListener(v -> finish());
        tvEventTitle.setText(!TextUtils.isEmpty(eventTitle) ? eventTitle : "Campus Event");

        adapter = new AttendeeAdapter();
        rvAttendees.setLayoutManager(new LinearLayoutManager(this));
        rvAttendees.setAdapter(adapter);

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
                adapter.setAttendees(list);
                tvTotalRegistered.setText(String.valueOf(list.size()));
                tvTotalAttended.setText(String.valueOf(attendedCount));
                tvEmpty.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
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

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (attendeesRef != null && attendeesListener != null) {
            attendeesRef.removeEventListener(attendeesListener);
        }
    }
}
