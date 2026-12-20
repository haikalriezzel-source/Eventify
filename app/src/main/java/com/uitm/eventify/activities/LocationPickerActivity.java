package com.uitm.eventify.activities;

import android.content.Context;
import android.content.Intent;
import android.location.Address;
import android.location.Geocoder;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.uitm.eventify.R;
import com.uitm.eventify.models.VenuePreset;
import com.uitm.eventify.utils.LocationUtils;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Interactive Map Location Picker Activity (activity_location_picker.xml).
 *
 * Allows Event Organisers (Admins) in CreateEditEventActivity to drop or drag a pin anywhere
 * on Google Maps (or search a UiTM Shah Alam building) instead of typing latitude/longitude
 * numbers manually.
 *
 * Features:
 *   - Tap anywhere on the map or drag the marker to update coordinates immediately.
 *   - Search bar supporting UiTM venue presets + background Android Geocoder lookup.
 *   - Reverse geocoding (lat/lng -> readable address/place name) on a background thread.
 *   - Returns EXTRA_LAT, EXTRA_LNG, and EXTRA_VENUE_NAME via setResult(RESULT_OK, data).
 */
public class LocationPickerActivity extends AppCompatActivity implements OnMapReadyCallback {

    public static final String EXTRA_LAT = "extra_picked_lat";
    public static final String EXTRA_LNG = "extra_picked_lng";
    public static final String EXTRA_VENUE_NAME = "extra_picked_venue_name";

    private GoogleMap googleMap;
    private Marker selectedMarker;
    private EditText etSearch;
    private TextView tvPickedPlaceName, tvPickedCoords;

    private double selectedLat = LocationUtils.UITM_SHAH_ALAM_LAT;
    private double selectedLng = LocationUtils.UITM_SHAH_ALAM_LNG;
    private String selectedPlaceName = "UiTM Shah Alam";

    private final ExecutorService geocoderExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_location_picker);

        // Load initial coordinates passed from CreateEditEventActivity (defaults to UiTM Shah Alam)
        selectedLat = getIntent().getDoubleExtra(EXTRA_LAT, LocationUtils.UITM_SHAH_ALAM_LAT);
        selectedLng = getIntent().getDoubleExtra(EXTRA_LNG, LocationUtils.UITM_SHAH_ALAM_LNG);
        String initialVenue = getIntent().getStringExtra(EXTRA_VENUE_NAME);
        if (!TextUtils.isEmpty(initialVenue)) {
            selectedPlaceName = initialVenue;
        }

        // Bind XML views
        ImageButton btnBack = findViewById(R.id.btnPickerBack);
        etSearch = findViewById(R.id.etPickerSearch);
        MaterialButton btnSearch = findViewById(R.id.btnPickerSearch);
        FloatingActionButton fabRecenter = findViewById(R.id.fabPickerRecenter);
        tvPickedPlaceName = findViewById(R.id.tvPickedPlaceName);
        tvPickedCoords = findViewById(R.id.tvPickedCoords);
        MaterialButton btnConfirm = findViewById(R.id.btnConfirmLocation);

        updateSummaryCard();

        // Wire click listeners
        btnBack.setOnClickListener(v -> finish());
        btnSearch.setOnClickListener(v -> searchLocation());
        etSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                searchLocation();
                return true;
            }
            return false;
        });

        fabRecenter.setOnClickListener(v -> {
            LatLng uitm = new LatLng(LocationUtils.UITM_SHAH_ALAM_LAT, LocationUtils.UITM_SHAH_ALAM_LNG);
            if (googleMap != null) {
                googleMap.animateCamera(CameraUpdateFactory.newLatLngZoom(uitm, 16f));
            }
        });

        btnConfirm.setOnClickListener(v -> {
            Intent result = new Intent();
            result.putExtra(EXTRA_LAT, selectedLat);
            result.putExtra(EXTRA_LNG, selectedLng);
            result.putExtra(EXTRA_VENUE_NAME, selectedPlaceName);
            setResult(RESULT_OK, result);
            finish();
        });

        // Initialize SupportMapFragment
        SupportMapFragment mapFragment = (SupportMapFragment)
                getSupportFragmentManager().findFragmentById(R.id.locationPickerMap);
        if (mapFragment != null) {
            mapFragment.getMapAsync(this);
        }
    }

    @Override
    public void onMapReady(@NonNull GoogleMap map) {
        this.googleMap = map;
        googleMap.getUiSettings().setZoomControlsEnabled(true);
        googleMap.getUiSettings().setCompassEnabled(true);

        // Place initial draggable marker
        LatLng startPos = new LatLng(selectedLat, selectedLng);
        placeOrMovePin(startPos, selectedPlaceName, false);
        googleMap.moveCamera(CameraUpdateFactory.newLatLngZoom(startPos, 16f));

        // Tap anywhere on the map to pin that exact coordinate
        googleMap.setOnMapClickListener(latLng -> {
            placeOrMovePin(latLng, "Loading address...", true);
        });

        // Allow dragging the pin for fine adjustment
        googleMap.setOnMarkerDragListener(new GoogleMap.OnMarkerDragListener() {
            @Override
            public void onMarkerDragStart(@NonNull Marker marker) {}

            @Override
            public void onMarkerDrag(@NonNull Marker marker) {}

            @Override
            public void onMarkerDragEnd(@NonNull Marker marker) {
                placeOrMovePin(marker.getPosition(), "Loading address...", true);
            }
        });
    }

    /** Moves (or creates) the draggable map pin and optionally reverse-geocodes the place name. */
    private void placeOrMovePin(LatLng latLng, String tempLabel, boolean reverseGeocode) {
        selectedLat = latLng.latitude;
        selectedLng = latLng.longitude;
        selectedPlaceName = tempLabel;

        if (googleMap != null) {
            if (selectedMarker == null) {
                selectedMarker = googleMap.addMarker(new MarkerOptions()
                        .position(latLng)
                        .title("Event Location")
                        .draggable(true));
            } else {
                selectedMarker.setPosition(latLng);
            }
        }

        updateSummaryCard();
        if (reverseGeocode) {
            resolveAddressForLatLng(selectedLat, selectedLng);
        }
    }

    /** Refreshes the bottom confirmation card with the current place name and coordinates. */
    private void updateSummaryCard() {
        tvPickedPlaceName.setText(selectedPlaceName);
        tvPickedCoords.setText(String.format(Locale.US,
                "Lat: %.4f, Lng: %.4f", selectedLat, selectedLng));
    }

    /** Uses Android Geocoder on a background thread to convert pinned coordinates into a readable name. */
    private void resolveAddressForLatLng(double lat, double lng) {
        Context appContext = getApplicationContext();
        geocoderExecutor.execute(() -> {
            String resolved = String.format(Locale.US, "Pinned Location (%.4f, %.4f)", lat, lng);
            try {
                Geocoder geocoder = new Geocoder(appContext, Locale.getDefault());
                List<Address> list = geocoder.getFromLocation(lat, lng, 1);
                if (list != null && !list.isEmpty()) {
                    Address addr = list.get(0);
                    String feature = addr.getFeatureName();
                    String line = addr.getAddressLine(0);
                    if (!TextUtils.isEmpty(feature) && !feature.matches("^[0-9\\-+ ]+$")) {
                        resolved = feature;
                    } else if (!TextUtils.isEmpty(line)) {
                        resolved = line;
                    }
                }
            } catch (Exception ignored) {
            }
            String finalName = resolved;
            mainHandler.post(() -> {
                if (!isFinishing()) {
                    selectedPlaceName = finalName;
                    updateSummaryCard();
                }
            });
        });
    }

    /** Searches UiTM campus presets first, then falls back to Android Geocoder. */
    private void searchLocation() {
        if (googleMap == null) return;
        String query = etSearch.getText().toString().trim();
        if (TextUtils.isEmpty(query)) {
            Toast.makeText(this, "Enter a campus venue or address to search.", Toast.LENGTH_SHORT).show();
            return;
        }
        hideKeyboard();

        // 1. Check built-in UiTM Shah Alam presets for instant match
        String lower = query.toLowerCase(Locale.getDefault());
        for (VenuePreset preset : LocationUtils.getUitmVenuePresets()) {
            if (!preset.getName().startsWith("Custom Venue")
                    && preset.getName().toLowerCase(Locale.getDefault()).contains(lower)) {
                LatLng pos = new LatLng(preset.getLatitude(), preset.getLongitude());
                placeOrMovePin(pos, preset.getName(), false);
                googleMap.animateCamera(CameraUpdateFactory.newLatLngZoom(pos, 17f));
                return;
            }
        }

        // 2. Fallback to Android Geocoder
        Context appContext = getApplicationContext();
        geocoderExecutor.execute(() -> {
            try {
                Geocoder geocoder = new Geocoder(appContext, Locale.getDefault());
                List<Address> results = geocoder.getFromLocationName(query + ", UiTM Shah Alam", 1);
                if (results == null || results.isEmpty()) {
                    results = geocoder.getFromLocationName(query, 1);
                }
                List<Address> finalResults = results;
                mainHandler.post(() -> {
                    if (isFinishing() || googleMap == null) return;
                    if (finalResults != null && !finalResults.isEmpty()) {
                        Address addr = finalResults.get(0);
                        LatLng pos = new LatLng(addr.getLatitude(), addr.getLongitude());
                        placeOrMovePin(pos, query, false);
                        googleMap.animateCamera(CameraUpdateFactory.newLatLngZoom(pos, 17f));
                    } else {
                        Toast.makeText(this, "Location \"" + query + "\" not found.", Toast.LENGTH_SHORT).show();
                    }
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    if (!isFinishing()) {
                        Toast.makeText(this, "Search failed. Check internet connection.", Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null && etSearch != null) {
            imm.hideSoftInputFromWindow(etSearch.getWindowToken(), 0);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        geocoderExecutor.shutdownNow();
    }
}
