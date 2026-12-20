package com.uitm.eventify.activities;

import android.Manifest;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.ValueEventListener;
import com.uitm.eventify.R;
import com.uitm.eventify.models.Event;
import com.uitm.eventify.models.VenuePreset;
import com.uitm.eventify.utils.FirebaseHelper;
import com.uitm.eventify.utils.ImageUtils;
import com.uitm.eventify.utils.LocationUtils;
import com.uitm.eventify.utils.NetworkUtils;

import java.io.File;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * Admin Event Create & Edit Activity (activity_create_edit_event.xml).
 *
 * Dual-mode form:
 *   - Create mode (no EXTRA_EVENT_ID): Generates a new Firebase push key and publishes to /events/<id>.
 *   - Edit mode (with EXTRA_EVENT_ID): Loads existing event data and updates /events/<id> while
 *     preserving registeredCount, createdBy, and createdAt.
 *
 * Mobile features integrated:
 *   - Camera capture (via FileProvider + TakePicture) & Gallery picker (via GetContent).
 *   - Automatic image resize (~600px) & Base64 JPEG (60%) encoding stored directly in Realtime DB.
 *   - UiTM Shah Alam Venue Preset Spinner auto-populating accurate campus GPS coordinates.
 *   - Native DatePickerDialog & TimePickerDialog + full setError() field validation.
 */
public class CreateEditEventActivity extends AppCompatActivity {

    public static final String EXTRA_EVENT_ID = "extra_event_id";

    // Fixed list of event categories matching HomeFragment filter chips
    private static final String[] CATEGORIES = {
            "Academic", "Club", "Sports", "Career", "Cultural"
    };

    private TextView tvHeader, tvClearPoster;
    private ImageView ivPosterPreview;
    private Spinner spinnerCategory, spinnerVenuePreset;
    private TextInputEditText etTitle, etDate, etTime, etVenue, etLat, etLng;
    private TextInputEditText etOrganizer, etContact, etMaxParticipants, etDescription;
    private MaterialButton btnSaveEvent;
    private ProgressBar pbSaveEvent;

    private List<VenuePreset> venuePresets;
    private String editingEventId;
    private Event existingEvent;
    // Holds the compressed Base64 poster string (empty if using default campus banner)
    private String posterBase64 = "";
    // Temporary FileProvider Uri where the Camera app writes captured poster photos
    private Uri cameraOutputUri;
    // Prevents Spinner's initial auto-selection callback from overwriting loaded venue fields in Edit mode
    private boolean suppressVenueSelection = false;

    /** Requests runtime CAMERA permission before opening the Camera app. */
    private final ActivityResultLauncher<String> cameraPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    launchCameraCapture();
                } else {
                    Toast.makeText(this, "Camera permission is required to take a poster photo.",
                            Toast.LENGTH_SHORT).show();
                }
            });

    /** Receives the Camera capture result from TakePicture(). */
    private final ActivityResultLauncher<Uri> takePictureLauncher =
            registerForActivityResult(new ActivityResultContracts.TakePicture(), success -> {
                if (success && cameraOutputUri != null) {
                    processSelectedImageUri(cameraOutputUri);
                }
            });

    /** Receives an image Uri chosen from the device Gallery. */
    private final ActivityResultLauncher<String> galleryPickerLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) {
                    processSelectedImageUri(uri);
                }
            });

    /** Receives pinned map coordinates & place name from LocationPickerActivity. */
    private final ActivityResultLauncher<Intent> locationPickerLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Intent data = result.getData();
                    double lat = data.getDoubleExtra(LocationPickerActivity.EXTRA_LAT, LocationUtils.UITM_SHAH_ALAM_LAT);
                    double lng = data.getDoubleExtra(LocationPickerActivity.EXTRA_LNG, LocationUtils.UITM_SHAH_ALAM_LNG);
                    String venueName = data.getStringExtra(LocationPickerActivity.EXTRA_VENUE_NAME);

                    etLat.setText(String.format(Locale.US, "%.4f", lat));
                    etLng.setText(String.format(Locale.US, "%.4f", lng));
                    etLat.setError(null);
                    etLng.setError(null);

                    if (!TextUtils.isEmpty(venueName) && !venueName.startsWith("Pinned Location")) {
                        etVenue.setText(venueName);
                        etVenue.setError(null);
                    } else if (TextUtils.isEmpty(getText(etVenue)) && !TextUtils.isEmpty(venueName)) {
                        etVenue.setText(venueName);
                        etVenue.setError(null);
                    }
                    Toast.makeText(this, "Location pinned from map!", Toast.LENGTH_SHORT).show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_create_edit_event);

        // Bind XML views
        ImageButton btnBack = findViewById(R.id.btnCreateEditBack);
        tvHeader = findViewById(R.id.tvCreateEditHeader);
        ivPosterPreview = findViewById(R.id.ivPosterPreview);
        tvClearPoster = findViewById(R.id.tvClearPoster);
        MaterialButton btnCamera = findViewById(R.id.btnTakePosterPhoto);
        MaterialButton btnGallery = findViewById(R.id.btnPickPosterGallery);
        MaterialButton btnPickLocationOnMap = findViewById(R.id.btnPickLocationOnMap);

        spinnerCategory = findViewById(R.id.spinnerCategory);
        spinnerVenuePreset = findViewById(R.id.spinnerVenuePreset);

        etTitle = findViewById(R.id.etEventTitle);
        etDate = findViewById(R.id.etEventDate);
        etTime = findViewById(R.id.etEventTime);
        etVenue = findViewById(R.id.etEventVenue);
        etLat = findViewById(R.id.etEventLat);
        etLng = findViewById(R.id.etEventLng);
        etOrganizer = findViewById(R.id.etEventOrganizer);
        etContact = findViewById(R.id.etEventContact);
        etMaxParticipants = findViewById(R.id.etEventMaxParticipants);
        etDescription = findViewById(R.id.etEventDescription);
        btnSaveEvent = findViewById(R.id.btnSaveEvent);
        pbSaveEvent = findViewById(R.id.pbSaveEvent);

        // Wire poster and navigation listeners
        btnBack.setOnClickListener(v -> finish());
        btnCamera.setOnClickListener(v -> requestCameraAndCapture());
        btnGallery.setOnClickListener(v -> galleryPickerLauncher.launch("image/*"));
        tvClearPoster.setOnClickListener(v -> clearPoster());
        btnPickLocationOnMap.setOnClickListener(v -> openLocationPicker());

        setupSpinners();
        setupDateTimePickers();

        btnSaveEvent.setOnClickListener(v -> validateAndSaveEvent());

        // Switch into Edit mode if an existing eventId was passed from AdminManageFragment
        editingEventId = getIntent().getStringExtra(EXTRA_EVENT_ID);
        if (!TextUtils.isEmpty(editingEventId)) {
            tvHeader.setText("Edit Campus Event");
            btnSaveEvent.setText("Update Event");
            suppressVenueSelection = true;
            loadExistingEvent(editingEventId);
        }
    }

    /** Opens LocationPickerActivity so the Admin can drop a pin directly on Google Maps. */
    private void openLocationPicker() {
        Intent intent = new Intent(this, LocationPickerActivity.class);
        try {
            intent.putExtra(LocationPickerActivity.EXTRA_LAT, Double.parseDouble(getText(etLat)));
            intent.putExtra(LocationPickerActivity.EXTRA_LNG, Double.parseDouble(getText(etLng)));
        } catch (Exception ignored) {
            intent.putExtra(LocationPickerActivity.EXTRA_LAT, LocationUtils.UITM_SHAH_ALAM_LAT);
            intent.putExtra(LocationPickerActivity.EXTRA_LNG, LocationUtils.UITM_SHAH_ALAM_LNG);
        }
        intent.putExtra(LocationPickerActivity.EXTRA_VENUE_NAME, getText(etVenue));
        locationPickerLauncher.launch(intent);
    }

    /** Populates the Category Spinner and UiTM Shah Alam Venue Preset Spinner. */
    private void setupSpinners() {
        ArrayAdapter<String> catAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_dropdown_item, CATEGORIES);
        spinnerCategory.setAdapter(catAdapter);

        venuePresets = LocationUtils.getUitmVenuePresets();
        ArrayAdapter<VenuePreset> venueAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_dropdown_item, venuePresets);
        spinnerVenuePreset.setAdapter(venueAdapter);

        // Selecting a campus landmark auto-fills Venue Name, Latitude, and Longitude
        spinnerVenuePreset.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (suppressVenueSelection) {
                    suppressVenueSelection = false;
                    return;
                }
                VenuePreset preset = venuePresets.get(position);
                if (!preset.getName().startsWith("Custom Venue")) {
                    etVenue.setText(preset.getName());
                }
                etLat.setText(String.format(Locale.US, "%.4f", preset.getLatitude()));
                etLng.setText(String.format(Locale.US, "%.4f", preset.getLongitude()));
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    /** Attaches native DatePickerDialog (YYYY-MM-DD) and TimePickerDialog (HH:mm) to date/time fields. */
    private void setupDateTimePickers() {
        etDate.setOnClickListener(v -> {
            Calendar cal = Calendar.getInstance();
            DatePickerDialog dialog = new DatePickerDialog(
                    this,
                    (view, year, month, dayOfMonth) -> {
                        String formatted = String.format(Locale.US, "%04d-%02d-%02d",
                                year, month + 1, dayOfMonth);
                        etDate.setText(formatted);
                        etDate.setError(null);
                    },
                    cal.get(Calendar.YEAR),
                    cal.get(Calendar.MONTH),
                    cal.get(Calendar.DAY_OF_MONTH)
            );
            dialog.show();
        });

        etTime.setOnClickListener(v -> {
            Calendar cal = Calendar.getInstance();
            TimePickerDialog dialog = new TimePickerDialog(
                    this,
                    (view, hourOfDay, minute) -> {
                        String formatted = String.format(Locale.US, "%02d:%02d", hourOfDay, minute);
                        etTime.setText(formatted);
                        etTime.setError(null);
                    },
                    cal.get(Calendar.HOUR_OF_DAY),
                    cal.get(Calendar.MINUTE),
                    true
            );
            dialog.show();
        });
    }

    /** Fetches an existing Event from Firebase to pre-populate the form during Edit mode. */
    private void loadExistingEvent(String eventId) {
        pbSaveEvent.setVisibility(View.VISIBLE);
        FirebaseHelper.getEventRef(eventId).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                pbSaveEvent.setVisibility(View.GONE);
                existingEvent = snapshot.getValue(Event.class);
                if (existingEvent == null) {
                    Toast.makeText(CreateEditEventActivity.this, "Event not found.", Toast.LENGTH_SHORT).show();
                    finish();
                    return;
                }
                etTitle.setText(existingEvent.getTitle());
                etDate.setText(existingEvent.getDate());
                etTime.setText(existingEvent.getTime());
                etVenue.setText(existingEvent.getVenueName());
                etLat.setText(String.format(Locale.US, "%.4f", existingEvent.getLatitude()));
                etLng.setText(String.format(Locale.US, "%.4f", existingEvent.getLongitude()));
                etOrganizer.setText(existingEvent.getOrganizerName());
                etContact.setText(existingEvent.getOrganizerContact());
                etMaxParticipants.setText(String.valueOf(existingEvent.getMaxParticipants()));
                etDescription.setText(existingEvent.getDescription());

                for (int i = 0; i < CATEGORIES.length; i++) {
                    if (CATEGORIES[i].equalsIgnoreCase(existingEvent.getCategory())) {
                        spinnerCategory.setSelection(i);
                        break;
                    }
                }

                posterBase64 = existingEvent.getPosterBase64() != null ? existingEvent.getPosterBase64() : "";
                if (!TextUtils.isEmpty(posterBase64)) {
                    ImageUtils.loadBase64OrPlaceholder(ivPosterPreview, posterBase64, R.drawable.bg_campus_banner);
                    tvClearPoster.setVisibility(View.VISIBLE);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                pbSaveEvent.setVisibility(View.GONE);
            }
        });
    }

    // --- Camera & Gallery Poster Capture Flow ---

    private void requestCameraAndCapture() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            launchCameraCapture();
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
        }
    }

    /** Creates a temporary cache file exposed via FileProvider and opens the system Camera app. */
    private void launchCameraCapture() {
        try {
            File postersDir = new File(getCacheDir(), "posters");
            if (!postersDir.exists()) {
                //noinspection ResultOfMethodCallIgnored
                postersDir.mkdirs();
            }
            File photoFile = new File(postersDir, "poster_" + System.currentTimeMillis() + ".jpg");
            cameraOutputUri = FileProvider.getUriForFile(
                    this, getPackageName() + ".fileprovider", photoFile);
            takePictureLauncher.launch(cameraOutputUri);
        } catch (Exception e) {
            Toast.makeText(this, "Unable to open camera: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    /** Downscales the selected photo, converts it to Base64 JPEG (60%), and previews it live. */
    private void processSelectedImageUri(Uri uri) {
        Bitmap bitmap = ImageUtils.uriToBitmap(this, uri);
        if (bitmap == null) {
            Toast.makeText(this, "Could not load selected image.", Toast.LENGTH_SHORT).show();
            return;
        }
        String encoded = ImageUtils.bitmapToBase64(bitmap);
        if (TextUtils.isEmpty(encoded)) {
            Toast.makeText(this, "Failed to compress poster image.", Toast.LENGTH_SHORT).show();
            return;
        }
        posterBase64 = encoded;
        ivPosterPreview.setImageBitmap(bitmap);
        tvClearPoster.setVisibility(View.VISIBLE);
        Toast.makeText(this, "Poster compressed & ready!", Toast.LENGTH_SHORT).show();
    }

    /** Resets poster back to default campus banner. */
    private void clearPoster() {
        posterBase64 = "";
        ivPosterPreview.setImageResource(R.drawable.bg_campus_banner);
        tvClearPoster.setVisibility(View.GONE);
    }

    // --- Form Validation & Firebase Save ---

    /** Validates every input field with setError(), builds the Event model, and saves to /events/<id>. */
    private void validateAndSaveEvent() {
        String title = getText(etTitle);
        String date = getText(etDate);
        String time = getText(etTime);
        String venue = getText(etVenue);
        String latStr = getText(etLat);
        String lngStr = getText(etLng);
        String organizer = getText(etOrganizer);
        String contact = getText(etContact);
        String maxStr = getText(etMaxParticipants);
        String description = getText(etDescription);

        boolean valid = true;

        if (TextUtils.isEmpty(title)) { etTitle.setError("Title is required"); valid = false; }
        else etTitle.setError(null);

        if (TextUtils.isEmpty(date)) { etDate.setError("Select a date"); valid = false; }
        else etDate.setError(null);

        if (TextUtils.isEmpty(time)) { etTime.setError("Select a time"); valid = false; }
        else etTime.setError(null);

        if (TextUtils.isEmpty(venue)) { etVenue.setError("Venue is required"); valid = false; }
        else etVenue.setError(null);

        // Validate numeric latitude (-90..90) and longitude (-180..180)
        double lat = LocationUtils.UITM_SHAH_ALAM_LAT;
        double lng = LocationUtils.UITM_SHAH_ALAM_LNG;
        try {
            lat = Double.parseDouble(latStr);
            if (lat < -90 || lat > 90) throw new NumberFormatException();
            etLat.setError(null);
        } catch (Exception e) {
            etLat.setError("Valid latitude required");
            valid = false;
        }

        try {
            lng = Double.parseDouble(lngStr);
            if (lng < -180 || lng > 180) throw new NumberFormatException();
            etLng.setError(null);
        } catch (Exception e) {
            etLng.setError("Valid longitude required");
            valid = false;
        }

        if (TextUtils.isEmpty(organizer)) { etOrganizer.setError("Organiser name is required"); valid = false; }
        else etOrganizer.setError(null);

        if (TextUtils.isEmpty(contact)) { etContact.setError("Contact is required"); valid = false; }
        else etContact.setError(null);

        int maxParticipants = 100;
        try {
            maxParticipants = Integer.parseInt(maxStr);
            if (maxParticipants <= 0) throw new NumberFormatException();
            etMaxParticipants.setError(null);
        } catch (Exception e) {
            etMaxParticipants.setError("Enter a number > 0");
            valid = false;
        }

        if (TextUtils.isEmpty(description)) { etDescription.setError("Description is required"); valid = false; }
        else etDescription.setError(null);

        if (!valid) return;
        if (!NetworkUtils.requireNetworkOrToast(this)) return;

        String uid = FirebaseHelper.getCurrentUid();
        if (uid == null) return;

        String category = CATEGORIES[spinnerCategory.getSelectedItemPosition()];
        String eventId = !TextUtils.isEmpty(editingEventId)
                ? editingEventId
                : FirebaseHelper.getEventsRef().push().getKey();
        if (eventId == null) {
            Toast.makeText(this, "Could not generate event ID.", Toast.LENGTH_SHORT).show();
            return;
        }

        // Preserve existing registration count & creation metadata when editing an existing event
        int regCount = existingEvent != null ? existingEvent.getRegisteredCount() : 0;
        long createdAt = existingEvent != null ? existingEvent.getCreatedAt() : System.currentTimeMillis();
        String createdBy = existingEvent != null && !TextUtils.isEmpty(existingEvent.getCreatedBy())
                ? existingEvent.getCreatedBy() : uid;

        Event event = new Event(
                eventId,
                title,
                description,
                category,
                date,
                time,
                venue,
                lat,
                lng,
                organizer,
                contact,
                maxParticipants,
                regCount,
                posterBase64,
                createdBy,
                createdAt
        );

        pbSaveEvent.setVisibility(View.VISIBLE);
        btnSaveEvent.setEnabled(false);

        FirebaseHelper.getEventRef(eventId).setValue(event)
                .addOnSuccessListener(unused -> {
                    pbSaveEvent.setVisibility(View.GONE);
                    Toast.makeText(this,
                            TextUtils.isEmpty(editingEventId) ? "Event published!" : "Event updated!",
                            Toast.LENGTH_SHORT).show();
                    finish();
                })
                .addOnFailureListener(e -> {
                    pbSaveEvent.setVisibility(View.GONE);
                    btnSaveEvent.setEnabled(true);
                    Toast.makeText(this, "Failed to save event: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
    }

    private String getText(TextInputEditText editText) {
        return editText.getText() != null ? editText.getText().toString().trim() : "";
    }
}
