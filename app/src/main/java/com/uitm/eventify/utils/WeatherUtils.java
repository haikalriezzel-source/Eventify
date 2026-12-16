package com.uitm.eventify.utils;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 3rd-Party REST API Utility — Open-Meteo Live Weather (Lab 7c Connectivity).
 *
 * Fetches real-time weather data (temperature, humidity, wind speed, and WMO condition code)
 * for UiTM Shah Alam or any campus event venue's GPS coordinates without needing an API key.
 *
 * Architecture:
 *   - Network HTTP GET runs off the UI thread inside a single background ExecutorService.
 *   - JSON response is parsed using Android's built-in org.json.JSONObject.
 *   - Results are posted safely back to the Main UI Thread via Handler(Looper.getMainLooper()).
 */
public final class WeatherUtils {

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private WeatherUtils() {
    }

    /** Immutable model holding parsed current weather measurements. */
    public static class WeatherData {
        public final double temperatureC;
        public final int humidityPercent;
        public final double windSpeedKmh;
        public final int weatherCode;
        public final String conditionLabel;

        public WeatherData(double temperatureC, int humidityPercent,
                           double windSpeedKmh, int weatherCode, String conditionLabel) {
            this.temperatureC = temperatureC;
            this.humidityPercent = humidityPercent;
            this.windSpeedKmh = windSpeedKmh;
            this.weatherCode = weatherCode;
            this.conditionLabel = conditionLabel;
        }

        /** Returns a clean one-line summary for compact cards (e.g., "31°C • Partly Cloudy • 72% RH • 8 km/h"). */
        public String formatCompact() {
            return String.format(Locale.getDefault(),
                    "%.0f°C • %s • Humidity %d%% • Wind %.0f km/h",
                    temperatureC, conditionLabel, humidityPercent, windSpeedKmh);
        }
    }

    /** Callback returning live weather data or an error message on the Main UI Thread. */
    public interface WeatherCallback {
        void onSuccess(WeatherData data);
        void onError(String message);
    }

    /**
     * Requests live weather from the free Open-Meteo REST API for the given latitude & longitude.
     */
    public static void fetchCurrentWeather(double latitude, double longitude, WeatherCallback callback) {
        if (callback == null) return;

        EXECUTOR.execute(() -> {
            HttpURLConnection connection = null;
            try {
                // Build Open-Meteo REST endpoint (no API key required)
                String apiUrl = String.format(Locale.US,
                        "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f"
                                + "&current=temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m",
                        latitude, longitude);

                URL url = new URL(apiUrl);
                connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("GET");
                connection.setConnectTimeout(8000);
                connection.setReadTimeout(8000);

                int responseCode = connection.getResponseCode();
                if (responseCode != HttpURLConnection.HTTP_OK) {
                    postError(callback, "Weather unavailable (HTTP " + responseCode + ")");
                    return;
                }

                // Read the JSON response stream line by line
                StringBuilder responseBuilder = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(connection.getInputStream()))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        responseBuilder.append(line);
                    }
                }

                // Parse JSON -> "current" object
                JSONObject root = new JSONObject(responseBuilder.toString());
                JSONObject current = root.getJSONObject("current");
                double temp = current.optDouble("temperature_2m", 0.0);
                int humidity = current.optInt("relative_humidity_2m", 0);
                double wind = current.optDouble("wind_speed_10m", 0.0);
                int code = current.optInt("weather_code", 0);

                WeatherData weatherData = new WeatherData(
                        temp, humidity, wind, code, describeWeatherCode(code));

                MAIN_HANDLER.post(() -> callback.onSuccess(weatherData));
            } catch (Exception e) {
                postError(callback, "Weather offline");
            } finally {
                if (connection != null) {
                    connection.disconnect();
                }
            }
        });
    }

    private static void postError(WeatherCallback callback, String message) {
        MAIN_HANDLER.post(() -> callback.onError(message));
    }

    /**
     * Converts Open-Meteo WMO weather interpretation codes into readable labels.
     */
    public static String describeWeatherCode(int code) {
        if (code == 0) return "Clear Sky";
        if (code == 1 || code == 2) return "Partly Cloudy";
        if (code == 3) return "Overcast";
        if (code == 45 || code == 48) return "Foggy";
        if (code >= 51 && code <= 57) return "Drizzle";
        if (code >= 61 && code <= 67) return "Rain";
        if (code >= 80 && code <= 82) return "Rain Showers";
        if (code >= 95 && code <= 99) return "Thunderstorm";
        return "Cloudy";
    }
}
