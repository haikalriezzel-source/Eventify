package com.uitm.eventify.fragments;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;
import com.uitm.eventify.R;
import com.uitm.eventify.activities.EventDetailActivity;
import com.uitm.eventify.adapters.EventAdapter;
import com.uitm.eventify.models.Event;
import com.uitm.eventify.utils.FirebaseHelper;
import com.uitm.eventify.utils.LocationUtils;
import com.uitm.eventify.utils.NetworkUtils;
import com.uitm.eventify.utils.WeatherUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Home Tab — Campus Event Discovery Feed (fragment_home.xml).
 *
 * Key features implemented here:
 *   1. Real-time Firebase Realtime Database listener on /events (auto-updates without manual reload).
 *   2. Live Search filtering by event title, venue name, or organiser name as the user types.
 *   3. Horizontal Material ChipGroup filtering by category (All, Academic, Club, Sports, Career, Cultural).
 *   4. GPS distance calculation via FusedLocationProviderClient passed into EventAdapter.
 *   5. ConnectivityManager offline indicator banner & Toast warning when there is no internet.
 */
public class HomeFragment extends Fragment {

    // UI Views
    private EditText etSearch;
    private ChipGroup chipGroupCategories;
    private SwipeRefreshLayout swipeRefresh;
    private RecyclerView rvEvents;
    private ProgressBar pbHome;
    private LinearLayout layoutEmpty, layoutOfflineBanner;
    private TextView tvCampusWeather;

    // Adapter and local cached event list for instant search/category filtering
    private EventAdapter adapter;
    private final List<Event> allEvents = new ArrayList<>();
    private String selectedCategory = "All";
    private String searchQuery = "";

    // Firebase real-time listener references (cleaned up in onDestroyView to prevent memory leaks)
    private DatabaseReference eventsRef;
    private ValueEventListener eventsListener;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_home, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        // 1. Bind XML views
        etSearch = view.findViewById(R.id.etSearchEvents);
        chipGroupCategories = view.findViewById(R.id.chipGroupCategories);
        swipeRefresh = view.findViewById(R.id.swipeRefreshHome);
        rvEvents = view.findViewById(R.id.rvHomeEvents);
        pbHome = view.findViewById(R.id.pbHome);
        layoutEmpty = view.findViewById(R.id.layoutHomeEmpty);
        layoutOfflineBanner = view.findViewById(R.id.layoutOfflineBanner);
        tvCampusWeather = view.findViewById(R.id.tvCampusWeather);
        View cardWeather = view.findViewById(R.id.cardCampusWeather);
        if (cardWeather != null) {
            // Tap weather card anytime to refresh live Shah Alam forecast
            cardWeather.setOnClickListener(v -> fetchCampusWeather());
        }

        // 2. Setup RecyclerView and click action to open EventDetailActivity
        adapter = new EventAdapter(event -> {
            if (getContext() == null) return;
            Intent intent = new Intent(getContext(), EventDetailActivity.class);
            intent.putExtra(EventDetailActivity.EXTRA_EVENT_ID, event.getEventId());
            startActivity(intent);
        });

        rvEvents.setLayoutManager(new LinearLayoutManager(getContext()));
        rvEvents.setAdapter(adapter);

        // 3. Configure search bar, category chips, and pull-to-refresh
        setupSearchAndChips();
        swipeRefresh.setColorSchemeResources(R.color.uitm_purple, R.color.uitm_gold);
        swipeRefresh.setOnRefreshListener(() -> {
            checkConnectivity();
            fetchLastKnownLocation();
            fetchCampusWeather();
            applyFilters();
            swipeRefresh.setRefreshing(false);
        });

        // 4. Run initial connectivity check, fetch GPS location, load live weather, and listen to Firebase /events
        checkConnectivity();
        fetchLastKnownLocation();
        fetchCampusWeather();
        subscribeEvents();
    }

    /**
     * Calls the Open-Meteo 3rd-party REST API (Lab 7c) to display current UiTM Shah Alam
     * temperature, sky condition, humidity, and wind speed.
     */
    private void fetchCampusWeather() {
        if (tvCampusWeather == null) return;
        if (!NetworkUtils.isConnected(getContext())) {
            tvCampusWeather.setText("Connect to internet to view live campus weather");
            return;
        }
        tvCampusWeather.setText("Updating Shah Alam weather...");
        WeatherUtils.fetchCurrentWeather(
                LocationUtils.UITM_SHAH_ALAM_LAT,
                LocationUtils.UITM_SHAH_ALAM_LNG,
                new WeatherUtils.WeatherCallback() {
                    @Override
                    public void onSuccess(WeatherUtils.WeatherData data) {
                        if (!isAdded() || tvCampusWeather == null) return;
                        tvCampusWeather.setText(data.formatCompact());
                    }

                    @Override
                    public void onError(String message) {
                        if (!isAdded() || tvCampusWeather == null) return;
                        tvCampusWeather.setText("Weather unavailable — tap to retry");
                    }
                });
    }

    /**
     * Checks device network state and toggles the red offline banner at the top of the feed.
     */
    private void checkConnectivity() {
        boolean connected = NetworkUtils.isConnected(getContext());
        layoutOfflineBanner.setVisibility(connected ? View.GONE : View.VISIBLE);
        if (!connected && getContext() != null) {
            Toast.makeText(getContext(), R.string.no_internet_toast, Toast.LENGTH_SHORT).show();
        }
    }

    /**
     * Attaches a TextWatcher for live keystroke search and a ChipGroup listener for category filtering.
     */
    private void setupSearchAndChips() {
        etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s != null ? s.toString().trim().toLowerCase(Locale.getDefault()) : "";
                applyFilters();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        chipGroupCategories.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                selectedCategory = "All";
            } else {
                Chip chip = group.findViewById(checkedIds.get(0));
                selectedCategory = chip != null ? chip.getText().toString() : "All";
            }
            applyFilters();
        });
    }

    /**
     * Reads the device's last known GPS location (if location permission is already granted)
     * and passes it to EventAdapter so each event card displays its distance (e.g., "0.6 km away").
     */
    private void fetchLastKnownLocation() {
        if (getContext() == null) return;
        boolean hasFine = ContextCompat.checkSelfPermission(getContext(),
                Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        boolean hasCoarse = ContextCompat.checkSelfPermission(getContext(),
                Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;

        if (!hasFine && !hasCoarse) return;

        try {
            FusedLocationProviderClient client = LocationServices.getFusedLocationProviderClient(getContext());
            client.getLastLocation().addOnSuccessListener(location -> {
                if (isAdded() && location != null) {
                    adapter.setUserLocation(location);
                }
            });
        } catch (SecurityException ignored) {
        }
    }

    /**
     * Attaches a real-time ValueEventListener to /events in Firebase Realtime Database.
     * Sorts events newest-first using createdAt and refreshes the filtered list automatically.
     */
    private void subscribeEvents() {
        pbHome.setVisibility(View.VISIBLE);
        eventsRef = FirebaseHelper.getEventsRef();
        eventsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isAdded()) return;
                pbHome.setVisibility(View.GONE);
                allEvents.clear();
                for (DataSnapshot child : snapshot.getChildren()) {
                    Event event = child.getValue(Event.class);
                    if (event != null) {
                        if (event.getEventId() == null) {
                            event.setEventId(child.getKey());
                        }
                        allEvents.add(event);
                    }
                }
                // Show most recently published campus events at the top
                Collections.sort(allEvents, (a, b) -> Long.compare(b.getCreatedAt(), a.getCreatedAt()));
                applyFilters();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                if (!isAdded()) return;
                pbHome.setVisibility(View.GONE);
                Toast.makeText(getContext(), "Failed to load events: " + error.getMessage(),
                        Toast.LENGTH_SHORT).show();
            }
        };
        eventsRef.addValueEventListener(eventsListener);
    }

    /**
     * Filters allEvents in memory by both the active category chip and the search query,
     * then updates the RecyclerView and toggles the empty-state illustration if 0 results match.
     */
    private void applyFilters() {
        List<Event> filtered = new ArrayList<>();
        for (Event event : allEvents) {
            boolean matchesCategory = "All".equalsIgnoreCase(selectedCategory)
                    || (event.getCategory() != null && event.getCategory().equalsIgnoreCase(selectedCategory));

            boolean matchesQuery = searchQuery.isEmpty()
                    || containsIgnoreCase(event.getTitle(), searchQuery)
                    || containsIgnoreCase(event.getVenueName(), searchQuery)
                    || containsIgnoreCase(event.getOrganizerName(), searchQuery);

            if (matchesCategory && matchesQuery) {
                filtered.add(event);
            }
        }
        adapter.setEvents(filtered);
        layoutEmpty.setVisibility(filtered.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private boolean containsIgnoreCase(@Nullable String value, String lowerQuery) {
        return value != null && value.toLowerCase(Locale.getDefault()).contains(lowerQuery);
    }

    /** Removes the Firebase listener when the Fragment view is destroyed to avoid leaks. */
    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (eventsRef != null && eventsListener != null) {
            eventsRef.removeEventListener(eventsListener);
        }
    }
}
