package com.uitm.eventify.utils;

import android.location.Location;

import com.uitm.eventify.models.VenuePreset;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * GPS & Campus Location utility (ICT602 Mobile Feature: GPS & Maps).
 * Stores UiTM Shah Alam default coordinates, calculates real-world distances using Android's
 * Location.distanceBetween(), and supplies landmark presets for event creation.
 */
public final class LocationUtils {

    // Center coordinates of UiTM Shah Alam main campus
    public static final double UITM_SHAH_ALAM_LAT = 3.0698;
    public static final double UITM_SHAH_ALAM_LNG = 101.5037;

    private LocationUtils() {
    }

    /**
     * Computes straight-line distance in meters between two GPS lat/lng points using WGS84 ellipsoid.
     */
    public static float distanceMeters(double startLat, double startLng,
                                       double endLat, double endLng) {
        float[] results = new float[1];
        Location.distanceBetween(startLat, startLng, endLat, endLng, results);
        return results[0];
    }

    /**
     * Formats distance into a user-friendly badge string:
     *   - Under 1 km -> "350 m away"
     *   - 1 km or more -> "1.4 km away"
     */
    public static String formatDistance(double startLat, double startLng,
                                        double endLat, double endLng) {
        float meters = distanceMeters(startLat, startLng, endLat, endLng);
        if (meters < 1000f) {
            return String.format(Locale.getDefault(), "%d m away", Math.round(meters));
        } else {
            return String.format(Locale.getDefault(), "%.1f km away", meters / 1000f);
        }
    }

    /**
     * Returns preset UiTM Shah Alam venues with accurate GPS coordinates for CreateEditEventActivity.
     */
    public static List<VenuePreset> getUitmVenuePresets() {
        List<VenuePreset> presets = new ArrayList<>();
        presets.add(new VenuePreset("Dewan Agung Tuanku Canselor (DATC)", 3.0674, 101.5015));
        presets.add(new VenuePreset("Dewan Sri Budiman", 3.0706, 101.5042));
        presets.add(new VenuePreset("KPPIM / FSKM (Kompleks Al-Khawarizmi)", 3.0715, 101.5008));
        presets.add(new VenuePreset("Perpustakaan Tun Abdul Razak (PTAR)", 3.0694, 101.5048));
        presets.add(new VenuePreset("Pusat Sukan UiTM Shah Alam", 3.0663, 101.4990));
        presets.add(new VenuePreset("Kompleks Kejuruteraan UiTM", 3.0686, 101.4976));
        presets.add(new VenuePreset("Custom Venue (Enter Manually)", UITM_SHAH_ALAM_LAT, UITM_SHAH_ALAM_LNG));
        return presets;
    }
}
