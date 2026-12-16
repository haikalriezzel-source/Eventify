package com.uitm.eventify.models;

import androidx.annotation.NonNull;

/**
 * Helper model holding a pre-configured UiTM Shah Alam campus venue and its GPS coordinates.
 * Used in CreateEditEventActivity's Venue Preset Spinner so admins can pick known landmarks
 * (e.g., DATC, Dewan Sri Budiman, KPPIM/FSKM) without typing latitude/longitude manually.
 */
public class VenuePreset {
    private final String name;
    private final double latitude;
    private final double longitude;

    public VenuePreset(String name, double latitude, double longitude) {
        this.name = name;
        this.latitude = latitude;
        this.longitude = longitude;
    }

    public String getName() { return name; }
    public double getLatitude() { return latitude; }
    public double getLongitude() { return longitude; }

    /**
     * ArrayAdapter displays the return value of toString() inside the Spinner dropdown list.
     */
    @NonNull
    @Override
    public String toString() {
        return name;
    }
}
