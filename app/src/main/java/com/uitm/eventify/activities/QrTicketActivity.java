package com.uitm.eventify.activities;

import android.graphics.Bitmap;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;
import com.uitm.eventify.R;
import com.uitm.eventify.models.Registration;
import com.uitm.eventify.utils.FirebaseHelper;
import com.uitm.eventify.utils.QrUtils;

import java.util.Locale;

/**
 * Digital QR Event Ticket Activity (activity_qr_ticket.xml).
 *
 * Displays a boarding-pass-style UiTM Shah Alam ticket containing:
 *   - ZXing-generated QR Code encoding "EVENTIFY|<eventId>|<studentUid>|<registrationId>"
 *   - Event title, date/time, venue, Student Name, Student ID, and reference number
 *   - Live Firebase listener: the moment an Admin scans this ticket on another phone,
 *     the badge flips in real time from "REGISTERED" (amber) to "ATTENDED ✓" (green).
 */
public class QrTicketActivity extends AppCompatActivity {

    public static final String EXTRA_EVENT_ID = "extra_event_id";

    private TextView tvEventTitle, tvDateTime, tvVenue, tvStatus;
    private TextView tvStudentName, tvStudentId, tvTicketRef;
    private ImageView ivQrCode;
    private ProgressBar pbQrTicket;

    private DatabaseReference regRef;
    private ValueEventListener regListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_qr_ticket);

        ImageButton btnBack = findViewById(R.id.btnQrBack);
        tvEventTitle = findViewById(R.id.tvTicketEventTitle);
        tvDateTime = findViewById(R.id.tvTicketDateTime);
        tvVenue = findViewById(R.id.tvTicketVenue);
        tvStatus = findViewById(R.id.tvTicketStatus);
        tvStudentName = findViewById(R.id.tvTicketStudentName);
        tvStudentId = findViewById(R.id.tvTicketStudentId);
        tvTicketRef = findViewById(R.id.tvTicketRef);
        ivQrCode = findViewById(R.id.ivQrCode);
        pbQrTicket = findViewById(R.id.pbQrTicket);

        btnBack.setOnClickListener(v -> finish());

        String eventId = getIntent().getStringExtra(EXTRA_EVENT_ID);
        String uid = FirebaseHelper.getCurrentUid();
        if (TextUtils.isEmpty(eventId) || TextUtils.isEmpty(uid)) {
            Toast.makeText(this, "Ticket not found.", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        observeTicket(eventId, uid);
    }

    /** Subscribes in real time to /registrations/<eventId>/<uid> to render and live-update the pass. */
    private void observeTicket(String eventId, String uid) {
        pbQrTicket.setVisibility(View.VISIBLE);
        regRef = FirebaseHelper.getRegistrationRef(eventId, uid);
        regListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                pbQrTicket.setVisibility(View.GONE);
                Registration reg = snapshot.getValue(Registration.class);
                if (reg == null) {
                    Toast.makeText(QrTicketActivity.this, "Registration no longer exists.", Toast.LENGTH_SHORT).show();
                    finish();
                    return;
                }
                bindTicket(reg);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                pbQrTicket.setVisibility(View.GONE);
                Toast.makeText(QrTicketActivity.this, "Failed to load QR ticket.", Toast.LENGTH_SHORT).show();
            }
        };
        regRef.addValueEventListener(regListener);
    }

    /** Populates all pass fields and generates the 650x650px ZXing QR code Bitmap. */
    private void bindTicket(Registration reg) {
        tvEventTitle.setText(reg.getEventTitle());
        tvDateTime.setText(String.format(Locale.getDefault(), "%s • %s",
                reg.getEventDate(), reg.getEventTime()));
        tvVenue.setText(reg.getVenueName());
        tvStudentName.setText(reg.getStudentName());
        tvStudentId.setText(reg.getStudentId());
        tvTicketRef.setText("Ref: " + reg.getRegistrationId());

        // Highlight status badge green once verified by admin
        if (reg.isAttended()) {
            tvStatus.setText("ATTENDED ✓");
            tvStatus.setBackgroundResource(R.drawable.bg_badge_green);
            tvStatus.setTextColor(ContextCompat.getColor(this, R.color.status_attended_text));
        } else {
            tvStatus.setText("REGISTERED");
            tvStatus.setBackgroundResource(R.drawable.bg_badge_amber);
            tvStatus.setTextColor(ContextCompat.getColor(this, R.color.status_registered_text));
        }

        // Encode payload into a crisp QR Bitmap using ZXing
        String payload = !TextUtils.isEmpty(reg.getQrPayload())
                ? reg.getQrPayload()
                : QrUtils.buildPayload(reg.getEventId(), reg.getStudentUid(), reg.getRegistrationId());

        Bitmap qrBitmap = QrUtils.generateQrBitmap(payload, 650);
        if (qrBitmap != null) {
            ivQrCode.setImageBitmap(qrBitmap);
        } else {
            Toast.makeText(this, "Could not generate QR code.", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (regRef != null && regListener != null) {
            regRef.removeEventListener(regListener);
        }
    }
}
