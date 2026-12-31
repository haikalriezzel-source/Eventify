package com.uitm.eventify.fragments;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;
import com.uitm.eventify.R;
import com.uitm.eventify.activities.EventDetailActivity;
import com.uitm.eventify.models.Event;
import com.uitm.eventify.models.VenuePreset;
import com.uitm.eventify.utils.FirebaseHelper;
import com.uitm.eventify.utils.LocationUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Map Tab — Interactive UiTM Shah Alam Campus Event Map (fragment_map.xml).
 *
 * Implements ICT602 Mobile Features: Google Maps SDK + Runtime GPS Location.
 *   - Centers by default on UiTM Shah Alam (3.0698, 101.5037).
 *   - Requests ACCESS_FINE_LOCATION at runtime and enables the user's live blue GPS dot.
 *   - Plots color-coded markers for every event in Firebase /events based on category.
 *   - Tapping a marker's info window opens EventDetailActivity for that event.
 */
public class MapFragment extends Fragment implements OnMapReadyCallback {

    private GoogleMap googleMap;
    private TextView tvMapSubtitle;
    private EditText etMapSearch;
    private Marker searchMarker;
    private Location userLocation;
    private int currentMapType = GoogleMap.MAP_TYPE_NORMAL;
    private final List<Event> eventList = new ArrayList<>();
    private final ExecutorService geocoderExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    // Firebase real-time listener references
    private DatabaseReference eventsRef;
    private ValueEventListener eventsListener;

    /** Modern ActivityResultLauncher handling the runtime Location permission popup. */
    private final ActivityResultLauncher<String> locationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    enableUserLocationLayer();
                } else if (isAdded()) {
                    Toast.makeText(getContext(),
                            "Location permission denied. Showing UiTM Shah Alam campus.",
                            Toast.LENGTH_SHORT).show();
                }
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_map, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        tvMapSubtitle = view.findViewById(R.id.tvMapSubtitle);
        etMapSearch = view.findViewById(R.id.etMapSearch);
        MaterialButton btnMapSearch = view.findViewById(R.id.btnMapSearch);
        FloatingActionButton fabMapType = view.findViewById(R.id.fabMapType);
        FloatingActionButton fabRecenter = view.findViewById(R.id.fabRecenterCampus);

        fabRecenter.setOnClickListener(v -> recenterOnCampus());
        fabMapType.setOnClickListener(v -> cycleMapType());
        btnMapSearch.setOnClickListener(v -> performMapSearch());
        etMapSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                performMapSearch();
                return true;
            }
            return false;
        });

        // Initialize the nested Google SupportMapFragment asynchronously (triggers onMapReady)
        SupportMapFragment mapFragment = (SupportMapFragment)
                getChildFragmentManager().findFragmentById(R.id.campusMapFragment);
        if (mapFragment != null) {
            mapFragment.getMapAsync(this);
        }

        // Start listening to campus events from Firebase
        subscribeEvents();
    }

    /**
     * Called once the GoogleMap instance is initialized and ready for camera/marker operations.
     */
    @Override
    public void onMapReady(@NonNull GoogleMap map) {
        this.googleMap = map;
        googleMap.getUiSettings().setZoomControlsEnabled(true);
        googleMap.getUiSettings().setCompassEnabled(true);
        googleMap.getUiSettings().setMapToolbarEnabled(true);

        recenterOnCampus();
        requestLocationAndEnableLayer();

        // Refresh live distance in the pin's info window whenever the user taps any event marker
        googleMap.setOnMarkerClickListener(marker -> {
            Object tag = marker.getTag();
            if (tag instanceof String && userLocation != null) {
                for (Event event : eventList) {
                    if (tag.equals(event.getEventId())) {
                        marker.setSnippet(buildMarkerSnippet(event));
                        break;
                    }
                }
            }
            // Return false so Google Maps still centers the pin and opens its info window
            return false;
        });

        // Tapping a pin's pop-up info bubble navigates directly to EventDetailActivity
        googleMap.setOnInfoWindowClickListener(marker -> {
            Object tag = marker.getTag();
            if (tag instanceof String && getContext() != null) {
                Intent intent = new Intent(getContext(), EventDetailActivity.class);
                intent.putExtra(EventDetailActivity.EXTRA_EVENT_ID, (String) tag);
                startActivity(intent);
            }
        });

        renderEventMarkers();
    }

    /** Smoothly moves the map camera back to the center of UiTM Shah Alam campus. */
    private void recenterOnCampus() {
        if (googleMap == null) return;
        LatLng uitm = new LatLng(LocationUtils.UITM_SHAH_ALAM_LAT, LocationUtils.UITM_SHAH_ALAM_LNG);
        googleMap.animateCamera(CameraUpdateFactory.newLatLngZoom(uitm, 15.5f));
    }

    /**
     * Cycles Google Map rendering layers (Normal -> Hybrid -> Satellite) just like Lab 8a.
     */
    private void cycleMapType() {
        if (googleMap == null || getContext() == null) return;
        String label;
        if (currentMapType == GoogleMap.MAP_TYPE_NORMAL) {
            currentMapType = GoogleMap.MAP_TYPE_HYBRID;
            label = "Hybrid Map";
        } else if (currentMapType == GoogleMap.MAP_TYPE_HYBRID) {
            currentMapType = GoogleMap.MAP_TYPE_SATELLITE;
            label = "Satellite Map";
        } else {
            currentMapType = GoogleMap.MAP_TYPE_NORMAL;
            label = "Normal Map";
        }
        googleMap.setMapType(currentMapType);
        Toast.makeText(getContext(), "Map View: " + label, Toast.LENGTH_SHORT).show();
    }

    /**
     * Searches campus landmarks or addresses using Android Geocoder (Lab 8a).
     * First checks UiTM Shah Alam preset venues for instant accuracy, then falls back to
     * Geocoder.getFromLocationName() on a background thread so the UI never freezes.
     */
    private void performMapSearch() {
        if (googleMap == null || getContext() == null || etMapSearch == null) return;
        String query = etMapSearch.getText().toString().trim();
        if (TextUtils.isEmpty(query)) {
            Toast.makeText(getContext(), "Enter a campus venue or place to search.", Toast.LENGTH_SHORT).show();
            return;
        }
        hideKeyboard();

        // 1. Fast match against known UiTM Shah Alam campus venue presets
        String lower = query.toLowerCase(Locale.getDefault());
        for (VenuePreset preset : LocationUtils.getUitmVenuePresets()) {
            if (!preset.getName().startsWith("Custom Venue")
                    && preset.getName().toLowerCase(Locale.getDefault()).contains(lower)) {
                focusSearchResult(new LatLng(preset.getLatitude(), preset.getLongitude()), preset.getName());
                return;
            }
        }

        // 2. Fallback to Android Geocoder on a background thread
        Context appContext = getContext().getApplicationContext();
        geocoderExecutor.execute(() -> {
            try {
                Geocoder geocoder = new Geocoder(appContext, Locale.getDefault());
                List<Address> addresses = geocoder.getFromLocationName(query + ", UiTM Shah Alam", 1);
                if (addresses == null || addresses.isEmpty()) {
                    addresses = geocoder.getFromLocationName(query, 1);
                }
                List<Address> finalResults = addresses;
                mainHandler.post(() -> {
                    if (!isAdded() || googleMap == null) return;
                    if (finalResults != null && !finalResults.isEmpty()) {
                        Address addr = finalResults.get(0);
                        LatLng latLng = new LatLng(addr.getLatitude(), addr.getLongitude());
                        focusSearchResult(latLng, query);
                    } else {
                        Toast.makeText(getContext(), "Location \"" + query + "\" not found.", Toast.LENGTH_SHORT).show();
                    }
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    if (isAdded()) {
                        Toast.makeText(getContext(), "Search failed. Check internet connection.", Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    /** Moves the map camera to the searched coordinate and drops a gold search pin. */
    private void focusSearchResult(LatLng latLng, String title) {
        if (googleMap == null) return;
        if (searchMarker != null) {
            searchMarker.remove();
        }
        String searchSnippet = "Searched location";
        if (userLocation != null) {
            searchSnippet = LocationUtils.formatDistance(
                    userLocation.getLatitude(), userLocation.getLongitude(),
                    latLng.latitude, latLng.longitude);
        }
        searchMarker = googleMap.addMarker(new MarkerOptions()
                .position(latLng)
                .title(title)
                .snippet(searchSnippet)
                .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_YELLOW)));
        if (searchMarker != null) {
            searchMarker.showInfoWindow();
        }
        googleMap.animateCamera(CameraUpdateFactory.newLatLngZoom(latLng, 17f));
    }

    private void hideKeyboard() {
        if (getActivity() == null || etMapSearch == null) return;
        InputMethodManager imm = (InputMethodManager)
                getActivity().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(etMapSearch.getWindowToken(), 0);
        }
    }

    /** Checks or requests ACCESS_FINE_LOCATION before activating Google Maps' blue GPS dot. */
    private void requestLocationAndEnableLayer() {
        if (getContext() == null) return;
        if (ContextCompat.checkSelfPermission(getContext(), Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {
            enableUserLocationLayer();
        } else {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION);
        }
    }

    /** Turns on Google Maps' built-in live blue dot and fetches user's GPS location for pin distances. */
    private void enableUserLocationLayer() {
        if (googleMap == null || getContext() == null) return;
        if (ContextCompat.checkSelfPermission(getContext(), Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {
            try {
                googleMap.setMyLocationEnabled(true);
                fetchUserLocation();
            } catch (SecurityException ignored) {
            }
        }
    }

    /**
     * Fetches the user's current GPS coordinates via FusedLocationProviderClient so tapped
     * event pins display live distance (e.g., "DATC • 450 m away • 2026-12-23 (12:00)").
     */
    private void fetchUserLocation() {
        if (getContext() == null) return;
        if (ContextCompat.checkSelfPermission(getContext(), Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        try {
            FusedLocationProviderClient client = LocationServices.getFusedLocationProviderClient(getContext());
            // Request a fresh location fix first; fall back to cached last location if unavailable
            client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null)
                    .addOnSuccessListener(location -> {
                        if (!isAdded()) return;
                        if (location != null) {
                            userLocation = location;
                            renderEventMarkers();
                        } else {
                            client.getLastLocation().addOnSuccessListener(lastLoc -> {
                                if (isAdded() && lastLoc != null) {
                                    userLocation = lastLoc;
                                    renderEventMarkers();
                                }
                            });
                        }
                    });
        } catch (SecurityException ignored) {
        }
    }

    /** Listens to /events in real time and re-renders map pins whenever events are added/edited/deleted. */
    private void subscribeEvents() {
        eventsRef = FirebaseHelper.getEventsRef();
        eventsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isAdded()) return;
                eventList.clear();
                for (DataSnapshot child : snapshot.getChildren()) {
                    Event event = child.getValue(Event.class);
                    if (event != null) {
                        if (event.getEventId() == null) {
                            event.setEventId(child.getKey());
                        }
                        eventList.add(event);
                    }
                }
                tvMapSubtitle.setText(String.format(Locale.getDefault(),
                        "UiTM Shah Alam • %d campus event(s) — Tap pin info to open",
                        eventList.size()));
                renderEventMarkers();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
            }
        };
        eventsRef.addValueEventListener(eventsListener);
    }

    /** Clears old markers and places a color-coded marker for every event with valid coordinates. */
    private void renderEventMarkers() {
        if (googleMap == null) return;
        googleMap.clear();

        for (Event event : eventList) {
            if (event.getLatitude() == 0.0 && event.getLongitude() == 0.0) continue;

            LatLng pos = new LatLng(event.getLatitude(), event.getLongitude());
            float hue = getCategoryHue(event.getCategory());
            String snippet = buildMarkerSnippet(event);

            Marker marker = googleMap.addMarker(new MarkerOptions()
                    .position(pos)
                    .title(event.getTitle())
                    .snippet(snippet)
                    .icon(BitmapDescriptorFactory.defaultMarker(hue)));
            if (marker != null) {
                // Attach eventId as marker tag so info-window clicks know which event to open
                marker.setTag(event.getEventId());
            }
        }
    }

    /** Formats the marker info window snippet with live GPS distance when user location is known. */
    private String buildMarkerSnippet(Event event) {
        if (userLocation != null) {
            String dist = LocationUtils.formatDistance(
                    userLocation.getLatitude(), userLocation.getLongitude(),
                    event.getLatitude(), event.getLongitude());
            return String.format(Locale.getDefault(), "%s • %s • %s (%s)",
                    event.getVenueName(), dist, event.getDate(), event.getTime());
        }
        return String.format(Locale.getDefault(), "%s • %s (%s)",
                event.getVenueName(), event.getDate(), event.getTime());
    }

    /** Maps each event category to a distinct Google Maps marker pin hue color. */
    private float getCategoryHue(@Nullable String category) {
        if (category == null) return BitmapDescriptorFactory.HUE_VIOLET;
        switch (category) {
            case "Academic":
                return BitmapDescriptorFactory.HUE_VIOLET;
            case "Club":
                return BitmapDescriptorFactory.HUE_AZURE;
            case "Sports":
                return BitmapDescriptorFactory.HUE_GREEN;
            case "Career":
                return BitmapDescriptorFactory.HUE_ORANGE;
            case "Cultural":
                return BitmapDescriptorFactory.HUE_ROSE;
            default:
                return BitmapDescriptorFactory.HUE_VIOLET;
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (eventsRef != null && eventsListener != null) {
            eventsRef.removeEventListener(eventsListener);
        }
    }
}
