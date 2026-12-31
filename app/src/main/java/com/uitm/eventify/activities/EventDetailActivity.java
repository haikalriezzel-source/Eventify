package com.uitm.eventify.activities;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.MutableData;
import com.google.firebase.database.Transaction;
import com.google.firebase.database.ValueEventListener;
import com.uitm.eventify.R;
import com.uitm.eventify.models.Event;
import com.uitm.eventify.models.Registration;
import com.uitm.eventify.models.User;
import com.uitm.eventify.utils.FirebaseHelper;
import com.uitm.eventify.utils.ImageUtils;
import com.uitm.eventify.utils.LocationUtils;
import com.uitm.eventify.utils.NetworkUtils;
import com.uitm.eventify.utils.QrUtils;
import com.uitm.eventify.utils.WeatherUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Event Detail Activity (activity_event_detail.xml).
 *
 * Shows full information for a selected UiTM Shah Alam campus event and integrates:
 *   1. Real-time Firebase listeners for /events/<eventId> and /registrations/<eventId>/<uid>.
 *   2. Live GPS distance badge from user's phone to the event venue (FusedLocationProviderClient).
 *   3. Embedded interactive Google Map preview pinned at the venue + "Directions" turn-by-turn Intent.
 *   4. Transactional Register / Cancel Registration flow that enforces maxParticipants quota,
 *      generates the QR payload, and lets registered students open QrTicketActivity directly.
 */
public class EventDetailActivity extends AppCompatActivity implements OnMapReadyCallback {

    public static final String EXTRA_EVENT_ID = "extra_event_id";

    // UI Views
    private ImageView ivPoster;
    private ImageButton btnBack;
    private TextView tvCategory, tvDistance, tvTitle, tvDateTime, tvVenue, tvCapacity;
    private TextView tvOrganizer, tvContact, tvDescription, tvDetailWeather;
    private MaterialButton btnGetDirections, btnRegisterAction, btnViewQr;
    private MaterialButton btnCallOrganizer, btnWhatsappOrganizer, btnEmailOrganizer;
    private View layoutOrganizerActions;
    private ProgressBar pbDetail;

    // Tracks whether weather was already loaded for this event to avoid redundant API calls
    private boolean weatherLoaded = false;

    // Regex patterns for extracting phone numbers & email addresses from organizerContact (Lab 7b)
    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("[\\w.+-]+@[\\w.-]+\\.[A-Za-z]{2,}");
    private static final Pattern PHONE_PATTERN =
            Pattern.compile("(\\+?\\d[\\d\\s\\-()]{6,}\\d)");

    // State & Firebase listeners
    private String eventId;
    private String currentUid;
    private Event currentEvent;
    private Registration currentRegistration;
    private boolean isAdminUser = false;
    private GoogleMap googleMap;

    private DatabaseReference eventRef;
    private ValueEventListener eventListener;
    private DatabaseReference regRef;
    private ValueEventListener regListener;

    /** Requests runtime location permission to calculate live distance to this event's venue. */
    private final ActivityResultLauncher<String> locationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    updateGpsDistance();
                } else {
                    tvDistance.setText("UiTM Shah Alam");
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_event_detail);

        // Read eventId from Intent extras and validate logged-in session
        eventId = getIntent().getStringExtra(EXTRA_EVENT_ID);
        currentUid = FirebaseHelper.getCurrentUid();
        if (TextUtils.isEmpty(eventId) || TextUtils.isEmpty(currentUid)) {
            Toast.makeText(this, "Event unavailable.", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        // Bind XML views
        ivPoster = findViewById(R.id.ivDetailPoster);
        btnBack = findViewById(R.id.btnDetailBack);
        tvCategory = findViewById(R.id.tvDetailCategory);
        tvDistance = findViewById(R.id.tvDetailDistance);
        tvTitle = findViewById(R.id.tvDetailTitle);
        tvDateTime = findViewById(R.id.tvDetailDateTime);
        tvVenue = findViewById(R.id.tvDetailVenue);
        tvCapacity = findViewById(R.id.tvDetailCapacity);
        tvOrganizer = findViewById(R.id.tvDetailOrganizer);
        tvContact = findViewById(R.id.tvDetailContact);
        tvDescription = findViewById(R.id.tvDetailDescription);
        tvDetailWeather = findViewById(R.id.tvDetailWeather);
        layoutOrganizerActions = findViewById(R.id.layoutOrganizerActions);
        btnCallOrganizer = findViewById(R.id.btnCallOrganizer);
        btnWhatsappOrganizer = findViewById(R.id.btnWhatsappOrganizer);
        btnEmailOrganizer = findViewById(R.id.btnEmailOrganizer);
        btnGetDirections = findViewById(R.id.btnGetDirections);
        btnRegisterAction = findViewById(R.id.btnRegisterAction);
        btnViewQr = findViewById(R.id.btnDetailViewQr);
        pbDetail = findViewById(R.id.pbDetail);

        // Attach click listeners
        btnBack.setOnClickListener(v -> finish());
        ivPoster.setOnClickListener(v -> {
            Intent intent = new Intent(this, PosterViewerActivity.class);
            intent.putExtra(PosterViewerActivity.EXTRA_EVENT_ID, eventId);
            startActivity(intent);
        });
        btnGetDirections.setOnClickListener(v -> openGoogleMapsDirections());
        btnRegisterAction.setOnClickListener(v -> handleRegisterOrCancel());
        btnViewQr.setOnClickListener(v -> openQrTicket());
        btnCallOrganizer.setOnClickListener(v -> dialOrganizer());
        btnWhatsappOrganizer.setOnClickListener(v -> whatsappOrganizer());
        btnEmailOrganizer.setOnClickListener(v -> emailOrganizer());

        // Load embedded Google Map preview
        SupportMapFragment mapFragment = (SupportMapFragment)
                getSupportFragmentManager().findFragmentById(R.id.mapPreviewFragment);
        if (mapFragment != null) {
            mapFragment.getMapAsync(this);
        }

        // Subscribe to real-time event data, user role (RBAC), and registration status
        observeUserRole();
        observeEvent();
        observeMyRegistration();
    }

    /** Checks /users/<uid>/role so Admins cannot register as students and instead see Admin actions. */
    private void observeUserRole() {
        FirebaseHelper.getUserRef(currentUid).child("role")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        String role = snapshot.getValue(String.class);
                        isAdminUser = "admin".equalsIgnoreCase(role);
                        updateActionButtons();
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                    }
                });
    }

    /** Subscribes to /events/<eventId> so capacity counts and details stay live. */
    private void observeEvent() {
        pbDetail.setVisibility(View.VISIBLE);
        eventRef = FirebaseHelper.getEventRef(eventId);
        eventListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                pbDetail.setVisibility(View.GONE);
                currentEvent = snapshot.getValue(Event.class);
                if (currentEvent == null) {
                    Toast.makeText(EventDetailActivity.this, "This event no longer exists.", Toast.LENGTH_SHORT).show();
                    finish();
                    return;
                }
                if (currentEvent.getEventId() == null) {
                    currentEvent.setEventId(eventId);
                }
                bindEvent(currentEvent);
                updateMapMarker();
                updateGpsDistance();
                fetchVenueWeather();
                updateActionButtons();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                pbDetail.setVisibility(View.GONE);
                Toast.makeText(EventDetailActivity.this, "Failed to load event.", Toast.LENGTH_SHORT).show();
            }
        };
        eventRef.addValueEventListener(eventListener);
    }

    /** Watches /registrations/<eventId>/<currentUid> to detect Registered / Attended / Not Registered. */
    private void observeMyRegistration() {
        regRef = FirebaseHelper.getRegistrationRef(eventId, currentUid);
        regListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                currentRegistration = snapshot.getValue(Registration.class);
                updateActionButtons();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
            }
        };
        regRef.addValueEventListener(regListener);
    }

    /** Displays event text details and decodes its Base64 poster image. */
    private void bindEvent(Event event) {
        tvTitle.setText(event.getTitle());
        tvCategory.setText(!TextUtils.isEmpty(event.getCategory()) ? event.getCategory() : "Campus");
        tvDateTime.setText(String.format(Locale.getDefault(), "%s • %s", event.getDate(), event.getTime()));
        tvVenue.setText(event.getVenueName());
        tvCapacity.setText(String.format(Locale.getDefault(), "%d / %d participants registered",
                Math.max(0, event.getRegisteredCount()), Math.max(0, event.getMaxParticipants())));
        tvOrganizer.setText(event.getOrganizerName());
        tvContact.setText(!TextUtils.isEmpty(event.getOrganizerContact()) ? event.getOrganizerContact() : "-");
        tvDescription.setText(event.getDescription());

        ImageUtils.loadBase64OrPlaceholder(ivPoster, event.getPosterBase64(), R.drawable.bg_campus_banner);

        // Show only the connectivity buttons matching available organizer contact info (Lab 7b)
        String phone = extractPhone(event.getOrganizerContact());
        String email = extractEmail(event.getOrganizerContact());
        boolean hasPhone = !TextUtils.isEmpty(phone);
        boolean hasEmail = !TextUtils.isEmpty(email);
        btnCallOrganizer.setVisibility(hasPhone ? View.VISIBLE : View.GONE);
        btnWhatsappOrganizer.setVisibility(hasPhone ? View.VISIBLE : View.GONE);
        btnEmailOrganizer.setVisibility(hasEmail ? View.VISIBLE : View.GONE);
        layoutOrganizerActions.setVisibility((hasPhone || hasEmail) ? View.VISIBLE : View.GONE);
    }

    // --- Organizer Connectivity Intents (Lab 7b: Phone Call, WhatsApp, Email) ---

    /** Opens the Android Dialer with the organiser's phone number (ACTION_DIAL — no runtime permission needed). */
    private void dialOrganizer() {
        if (currentEvent == null) return;
        String phone = extractPhone(currentEvent.getOrganizerContact());
        if (TextUtils.isEmpty(phone)) {
            Toast.makeText(this, "No phone number listed for this organiser.", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent dialIntent = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + phone));
        startActivity(dialIntent);
    }

    /** Launches WhatsApp chat with a pre-filled inquiry about this campus event via https://wa.me/. */
    private void whatsappOrganizer() {
        if (currentEvent == null) return;
        String phone = extractPhone(currentEvent.getOrganizerContact());
        if (TextUtils.isEmpty(phone)) {
            Toast.makeText(this, "No WhatsApp number listed for this organiser.", Toast.LENGTH_SHORT).show();
            return;
        }
        // Normalize Malaysian phone numbers (e.g., 012-3456789 -> 60123456789)
        String digits = phone.replaceAll("[^0-9]", "");
        if (digits.startsWith("0")) {
            digits = "6" + digits;
        }
        String message = "Hi " + currentEvent.getOrganizerName()
                + ", I have a question about \"" + currentEvent.getTitle() + "\" on Eventify UiTM.";
        Uri waUri = Uri.parse("https://wa.me/" + digits + "?text=" + Uri.encode(message));
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, waUri));
        } catch (Exception e) {
            Toast.makeText(this, "Unable to open WhatsApp.", Toast.LENGTH_SHORT).show();
        }
    }

    /** Opens the user's email app pre-addressed to the organiser with the event title as subject. */
    private void emailOrganizer() {
        if (currentEvent == null) return;
        String email = extractEmail(currentEvent.getOrganizerContact());
        if (TextUtils.isEmpty(email)) {
            Toast.makeText(this, "No email address listed for this organiser.", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent emailIntent = new Intent(Intent.ACTION_SENDTO);
        emailIntent.setData(Uri.parse("mailto:" + email));
        emailIntent.putExtra(Intent.EXTRA_SUBJECT, "Eventify Inquiry: " + currentEvent.getTitle());
        try {
            startActivity(Intent.createChooser(emailIntent, "Email Organiser"));
        } catch (Exception e) {
            Toast.makeText(this, "No email app installed.", Toast.LENGTH_SHORT).show();
        }
    }

    @Nullable
    private String extractEmail(@Nullable String contact) {
        if (TextUtils.isEmpty(contact)) return null;
        Matcher m = EMAIL_PATTERN.matcher(contact);
        return m.find() ? m.group() : null;
    }

    @Nullable
    private String extractPhone(@Nullable String contact) {
        if (TextUtils.isEmpty(contact)) return null;
        Matcher m = PHONE_PATTERN.matcher(contact);
        return m.find() ? m.group().trim() : null;
    }

    // --- Live Venue Weather (Open-Meteo 3rd-Party REST API — Lab 7c) ---

    /** Fetches current weather for the event venue's GPS coordinates once per visit. */
    private void fetchVenueWeather() {
        if (weatherLoaded || currentEvent == null || tvDetailWeather == null) return;
        weatherLoaded = true;
        if (!NetworkUtils.isConnected(this)) {
            tvDetailWeather.setText("Weather unavailable offline");
            return;
        }
        WeatherUtils.fetchCurrentWeather(
                currentEvent.getLatitude(),
                currentEvent.getLongitude(),
                new WeatherUtils.WeatherCallback() {
                    @Override
                    public void onSuccess(WeatherUtils.WeatherData data) {
                        if (!isFinishing() && tvDetailWeather != null) {
                            tvDetailWeather.setText("Live Venue Weather: " + data.formatCompact());
                        }
                    }

                    @Override
                    public void onError(String message) {
                        if (!isFinishing() && tvDetailWeather != null) {
                            tvDetailWeather.setText("Venue weather unavailable");
                        }
                    }
                });
    }

    /**
     * Dynamically styles the bottom sticky action bar according to registration & quota state:
     *   - Already Attended    -> Green disabled "Checked In (Attended)" + "QR Ticket" button
     *   - Already Registered  -> Red "Cancel Registration" + "QR Ticket" button
     *   - Event Full          -> Gray disabled "Event Full"
     *   - Available           -> Purple "Register Now"
     */
    private void updateActionButtons() {
        if (currentEvent == null) return;

        // Strict Admin RBAC: Admins only manage attendees for events they created
        if (isAdminUser) {
            btnViewQr.setVisibility(View.GONE);
            boolean isOwner = currentUid != null && currentUid.equals(currentEvent.getCreatedBy());
            if (isOwner) {
                btnRegisterAction.setText("View Attendees (Your Event)");
                btnRegisterAction.setEnabled(true);
                btnRegisterAction.setBackgroundTintList(
                        ContextCompat.getColorStateList(this, R.color.uitm_purple));
            } else {
                btnRegisterAction.setText("Managed by Another Organiser");
                btnRegisterAction.setEnabled(false);
                btnRegisterAction.setBackgroundTintList(
                        ContextCompat.getColorStateList(this, R.color.text_muted));
            }
            return;
        }

        if (currentRegistration != null) {
            btnViewQr.setVisibility(View.VISIBLE);
            if (currentRegistration.isAttended()) {
                btnRegisterAction.setText("Checked In (Attended)");
                btnRegisterAction.setEnabled(false);
                btnRegisterAction.setBackgroundTintList(
                        ContextCompat.getColorStateList(this, R.color.status_attended_text));
            } else {
                btnRegisterAction.setText("Cancel Registration");
                btnRegisterAction.setEnabled(true);
                btnRegisterAction.setBackgroundTintList(
                        ContextCompat.getColorStateList(this, R.color.status_full_text));
            }
        } else {
            btnViewQr.setVisibility(View.GONE);
            if (currentEvent.isFull()) {
                btnRegisterAction.setText("Event Full");
                btnRegisterAction.setEnabled(false);
                btnRegisterAction.setBackgroundTintList(
                        ContextCompat.getColorStateList(this, R.color.text_muted));
            } else {
                btnRegisterAction.setText("Register Now");
                btnRegisterAction.setEnabled(true);
                btnRegisterAction.setBackgroundTintList(
                        ContextCompat.getColorStateList(this, R.color.uitm_purple));
            }
        }
    }

    /** Dispatches Admin Attendee view, or Student Registration / Cancellation. */
    private void handleRegisterOrCancel() {
        if (currentEvent == null) return;

        // Admins open the Attendee List instead of registering as participants
        if (isAdminUser) {
            Intent intent = new Intent(this, AttendeeListActivity.class);
            intent.putExtra(AttendeeListActivity.EXTRA_EVENT_ID, eventId);
            intent.putExtra(AttendeeListActivity.EXTRA_EVENT_TITLE, currentEvent.getTitle());
            startActivity(intent);
            return;
        }

        if (!NetworkUtils.requireNetworkOrToast(this)) return;

        if (currentRegistration != null) {
            new AlertDialog.Builder(this)
                    .setTitle("Cancel Registration")
                    .setMessage("Are you sure you want to cancel your registration for \"" + currentEvent.getTitle() + "\"?")
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton("Yes, Cancel", (d, which) -> performCancelRegistration())
                    .show();
        } else {
            if (currentEvent.isFull()) {
                Toast.makeText(this, "Sorry, this event has reached maximum capacity.", Toast.LENGTH_SHORT).show();
                return;
            }
            performRegister();
        }
    }

    /**
     * Registers the logged-in student for this event:
     *   1. Reads the student's profile (/users/<uid>) to include fullName & studentId on the ticket.
     *   2. Runs a Firebase Transaction on /events/<eventId>/registeredCount to prevent overbooking.
     *   3. Writes the Registration (with QR payload) to /registrations/<eventId>/<uid> and
     *      indexes /userRegistrations/<uid>/<eventId> = true.
     */
    private void performRegister() {
        pbDetail.setVisibility(View.VISIBLE);
        btnRegisterAction.setEnabled(false);

        FirebaseHelper.getUserRef(currentUid).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                User user = snapshot.getValue(User.class);

                // Require a complete student profile (Full Name, Student ID, Faculty, Phone) before registering
                List<String> missingFields = getMissingProfileFields(user);
                if (!missingFields.isEmpty()) {
                    pbDetail.setVisibility(View.GONE);
                    btnRegisterAction.setEnabled(true);
                    showIncompleteProfileDialog(user, missingFields);
                    return;
                }

                String studentName = user.getFullName().trim();
                String studentId = user.getStudentId().trim();

                String regId = FirebaseHelper.getEventRegistrationsRef(eventId).push().getKey();
                if (regId == null) regId = "REG_" + System.currentTimeMillis();

                String qrPayload = QrUtils.buildPayload(eventId, currentUid, regId);
                Registration registration = new Registration(
                        regId,
                        eventId,
                        currentEvent.getTitle(),
                        currentEvent.getDate(),
                        currentEvent.getTime(),
                        currentEvent.getVenueName(),
                        currentUid,
                        studentName,
                        studentId,
                        qrPayload,
                        "Registered",
                        System.currentTimeMillis(),
                        0L
                );

                // Atomic Firebase Transaction ensures concurrent registrations cannot exceed quota
                FirebaseHelper.getEventRef(eventId).child("registeredCount")
                        .runTransaction(new Transaction.Handler() {
                            @NonNull
                            @Override
                            public Transaction.Result doTransaction(@NonNull MutableData currentData) {
                                Integer count = currentData.getValue(Integer.class);
                                int currentCount = count != null ? count : 0;
                                if (currentEvent.getMaxParticipants() > 0
                                        && currentCount >= currentEvent.getMaxParticipants()) {
                                    return Transaction.abort();
                                }
                                currentData.setValue(currentCount + 1);
                                return Transaction.success(currentData);
                            }

                            @Override
                            public void onComplete(@Nullable DatabaseError error, boolean committed,
                                                   @Nullable DataSnapshot currentData) {
                                if (!committed) {
                                    pbDetail.setVisibility(View.GONE);
                                    btnRegisterAction.setEnabled(true);
                                    Toast.makeText(EventDetailActivity.this,
                                            "Could not register — event may be full.", Toast.LENGTH_SHORT).show();
                                    return;
                                }

                                FirebaseHelper.getRegistrationRef(eventId, currentUid).setValue(registration);
                                FirebaseHelper.getUserRegistrationsRef(currentUid).child(eventId).setValue(true)
                                        .addOnSuccessListener(unused -> {
                                            pbDetail.setVisibility(View.GONE);
                                            Toast.makeText(EventDetailActivity.this,
                                                    "Registered! Your QR ticket is ready.", Toast.LENGTH_SHORT).show();
                                        })
                                        .addOnFailureListener(e -> {
                                            pbDetail.setVisibility(View.GONE);
                                            Toast.makeText(EventDetailActivity.this,
                                                    "Registration error: " + e.getMessage(), Toast.LENGTH_LONG).show();
                                        });
                            }
                        });
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                pbDetail.setVisibility(View.GONE);
                btnRegisterAction.setEnabled(true);
            }
        });
    }

    /** Returns true if a profile field is empty or holds a legacy placeholder like "Not set". */
    private boolean isBlankOrPlaceholder(@Nullable String value) {
        if (value == null) return true;
        String trimmed = value.trim();
        return trimmed.isEmpty()
                || trimmed.equalsIgnoreCase("Not set")
                || trimmed.equalsIgnoreCase("N/A")
                || trimmed.equals("-");
    }

    /** Returns a list of required profile fields that are still blank for the student. */
    private List<String> getMissingProfileFields(@Nullable User user) {
        List<String> missing = new ArrayList<>();
        if (user == null || isBlankOrPlaceholder(user.getFullName())) {
            missing.add("Full Name");
        }
        if (user == null || isBlankOrPlaceholder(user.getStudentId())) {
            missing.add("UiTM Student ID");
        }
        if (user == null || isBlankOrPlaceholder(user.getFaculty())) {
            missing.add("Faculty");
        }
        if (user == null || isBlankOrPlaceholder(user.getPhone())) {
            missing.add("Phone Number");
        }
        return missing;
    }

    /** Prompts the student to complete missing profile details before registering for an event. */
    private void showIncompleteProfileDialog(@Nullable User user, List<String> missingFields) {
        if (isFinishing()) return;
        String missingText = TextUtils.join(", ", missingFields);
        new AlertDialog.Builder(this)
                .setTitle("Complete Your Profile First")
                .setMessage("Please complete your student profile before registering for campus events.\n\nMissing: " + missingText)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton("Complete Profile", (d, which) -> showCompleteProfileDialog(user))
                .show();
    }

    /** Opens an inline profile completion dialog (reusing dialog_edit_profile.xml) and validates all 4 fields. */
    private void showCompleteProfileDialog(@Nullable User user) {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_edit_profile, null);
        TextInputEditText etFullName = dialogView.findViewById(R.id.etEditFullName);
        TextInputEditText etStudentId = dialogView.findViewById(R.id.etEditStudentId);
        TextInputEditText etFaculty = dialogView.findViewById(R.id.etEditFaculty);
        TextInputEditText etPhone = dialogView.findViewById(R.id.etEditPhone);

        if (user != null) {
            if (!isBlankOrPlaceholder(user.getFullName())) etFullName.setText(user.getFullName());
            if (!isBlankOrPlaceholder(user.getStudentId())) etStudentId.setText(user.getStudentId());
            if (!isBlankOrPlaceholder(user.getFaculty())) etFaculty.setText(user.getFaculty());
            if (!isBlankOrPlaceholder(user.getPhone())) etPhone.setText(user.getPhone());
        }

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Complete Student Profile")
                .setView(dialogView)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton("Save & Continue", null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String fullName = etFullName.getText() != null ? etFullName.getText().toString().trim() : "";
            String studentId = etStudentId.getText() != null ? etStudentId.getText().toString().trim() : "";
            String faculty = etFaculty.getText() != null ? etFaculty.getText().toString().trim() : "";
            String phone = etPhone.getText() != null ? etPhone.getText().toString().trim() : "";

            boolean valid = true;
            if (TextUtils.isEmpty(fullName)) { etFullName.setError("Full name is required"); valid = false; }
            else etFullName.setError(null);

            if (TextUtils.isEmpty(studentId)) { etStudentId.setError("UiTM Student ID is required"); valid = false; }
            else etStudentId.setError(null);

            if (TextUtils.isEmpty(faculty)) { etFaculty.setError("Faculty is required"); valid = false; }
            else etFaculty.setError(null);

            if (TextUtils.isEmpty(phone)) { etPhone.setError("Phone number is required"); valid = false; }
            else etPhone.setError(null);

            if (!valid) return;
            if (!NetworkUtils.requireNetworkOrToast(this)) return;

            Map<String, Object> updates = new HashMap<>();
            updates.put("fullName", fullName);
            updates.put("studentId", studentId);
            updates.put("faculty", faculty);
            updates.put("phone", phone);

            FirebaseHelper.getUserRef(currentUid).updateChildren(updates)
                    .addOnSuccessListener(unused -> {
                        dialog.dismiss();
                        Toast.makeText(this, "Profile completed! Registering now...", Toast.LENGTH_SHORT).show();
                        performRegister();
                    })
                    .addOnFailureListener(e -> Toast.makeText(this,
                            "Failed to save profile: " + e.getMessage(), Toast.LENGTH_LONG).show());
        }));
        dialog.show();
    }

    /** Removes the user's registration records and atomically decrements registeredCount. */
    private void performCancelRegistration() {
        pbDetail.setVisibility(View.VISIBLE);
        FirebaseHelper.getRegistrationRef(eventId, currentUid).removeValue();
        FirebaseHelper.getUserRegistrationsRef(currentUid).child(eventId).removeValue()
                .addOnSuccessListener(unused -> {
                    FirebaseHelper.getEventRef(eventId).child("registeredCount")
                            .runTransaction(new Transaction.Handler() {
                                @NonNull
                                @Override
                                public Transaction.Result doTransaction(@NonNull MutableData currentData) {
                                    Integer count = currentData.getValue(Integer.class);
                                    int next = Math.max(0, (count != null ? count : 1) - 1);
                                    currentData.setValue(next);
                                    return Transaction.success(currentData);
                                }

                                @Override
                                public void onComplete(@Nullable DatabaseError error, boolean committed,
                                                       @Nullable DataSnapshot currentData) {
                                    pbDetail.setVisibility(View.GONE);
                                    Toast.makeText(EventDetailActivity.this,
                                            "Registration cancelled.", Toast.LENGTH_SHORT).show();
                                }
                            });
                })
                .addOnFailureListener(e -> {
                    pbDetail.setVisibility(View.GONE);
                    Toast.makeText(EventDetailActivity.this,
                            "Cancel failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
    }

    /** Opens QrTicketActivity for this event. */
    private void openQrTicket() {
        Intent intent = new Intent(this, QrTicketActivity.class);
        intent.putExtra(QrTicketActivity.EXTRA_EVENT_ID, eventId);
        startActivity(intent);
    }

    /**
     * Launches Google Maps turn-by-turn navigation directly to the event's venue coordinates.
     * Falls back to opening Google Maps in the web browser if the Maps app isn't installed.
     */
    private void openGoogleMapsDirections() {
        if (currentEvent == null) return;
        Uri gmmUri = Uri.parse(String.format(Locale.US,
                "google.navigation:q=%f,%f", currentEvent.getLatitude(), currentEvent.getLongitude()));
        Intent mapIntent = new Intent(Intent.ACTION_VIEW, gmmUri);
        mapIntent.setPackage("com.google.android.apps.maps");
        if (mapIntent.resolveActivity(getPackageManager()) != null) {
            startActivity(mapIntent);
        } else {
            Uri webUri = Uri.parse(String.format(Locale.US,
                    "https://www.google.com/maps/dir/?api=1&destination=%f,%f",
                    currentEvent.getLatitude(), currentEvent.getLongitude()));
            startActivity(new Intent(Intent.ACTION_VIEW, webUri));
        }
    }

    /** Fetches current GPS coordinates and updates the live distance badge on the hero banner. */
    private void updateGpsDistance() {
        if (currentEvent == null) return;
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION);
            return;
        }
        try {
            FusedLocationProviderClient client = LocationServices.getFusedLocationProviderClient(this);
            client.getLastLocation().addOnSuccessListener(location -> {
                if (location != null && currentEvent != null) {
                    String dist = LocationUtils.formatDistance(
                            location.getLatitude(), location.getLongitude(),
                            currentEvent.getLatitude(), currentEvent.getLongitude());
                    tvDistance.setText(dist);
                } else {
                    tvDistance.setText("UiTM Shah Alam");
                }
            });
        } catch (SecurityException e) {
            tvDistance.setText("UiTM Shah Alam");
        }
    }

    @Override
    public void onMapReady(@NonNull GoogleMap map) {
        this.googleMap = map;
        googleMap.getUiSettings().setZoomControlsEnabled(true);
        updateMapMarker();
    }

    /** Places a marker at the event's venue coordinates on the embedded preview map. */
    private void updateMapMarker() {
        if (googleMap == null || currentEvent == null) return;
        googleMap.clear();
        LatLng venueLatLng = new LatLng(currentEvent.getLatitude(), currentEvent.getLongitude());
        googleMap.addMarker(new MarkerOptions()
                .position(venueLatLng)
                .title(currentEvent.getVenueName())
                .snippet(currentEvent.getTitle()));
        googleMap.moveCamera(CameraUpdateFactory.newLatLngZoom(venueLatLng, 16f));
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (eventRef != null && eventListener != null) {
            eventRef.removeEventListener(eventListener);
        }
        if (regRef != null && regListener != null) {
            regRef.removeEventListener(regListener);
        }
    }
}
