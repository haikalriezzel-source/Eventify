package com.uitm.eventify.models;

import java.io.Serializable;

/**
 * Data model representing a UiTM Shah Alam campus event stored in Firebase Realtime Database.
 *
 * Database path: /events/<eventId>
 * Implements Serializable so Event objects can be passed cleanly if needed.
 * Note: Event posters are compressed and stored directly as Base64 strings (posterBase64)
 * so the app does not require paid Firebase Storage (Blaze plan).
 */
public class Event implements Serializable {

    // Unique Firebase push key identifying this event
    private String eventId;
    // Short title of the event (e.g., "UiTM Tech & AI Symposium")
    private String title;
    // Detailed description shown on EventDetailActivity
    private String description;
    // Category used for chip filtering & map pin color: Academic | Club | Sports | Career | Cultural
    private String category;
    // Event date formatted as YYYY-MM-DD
    private String date;
    // Event start time formatted as HH:mm (24-hour)
    private String time;
    // Campus venue name (e.g., "Dewan Agung Tuanku Canselor (DATC)")
    private String venueName;
    // GPS latitude coordinate of the venue (used by Google Maps & distance calculation)
    private double latitude;
    // GPS longitude coordinate of the venue
    private double longitude;
    // Club, faculty, or society hosting the event
    private String organizerName;
    // Contact email or phone for inquiries
    private String organizerContact;
    // Maximum allowed participants (quota limit)
    private int maxParticipants;
    // Current count of registered students (updated atomically via Firebase Transaction)
    private int registeredCount;
    // JPEG-compressed Base64 poster image string (empty string if using default campus banner)
    private String posterBase64;
    // UID of the admin who created this event
    private String createdBy;
    // Epoch timestamp (milliseconds) when the event was created, used for newest-first sorting
    private long createdAt;

    /**
     * Required empty constructor for Firebase Realtime Database deserialization.
     */
    public Event() {
    }

    /**
     * Full constructor used when creating, editing, or seeding sample campus events.
     */
    public Event(String eventId, String title, String description, String category,
                 String date, String time, String venueName, double latitude, double longitude,
                 String organizerName, String organizerContact, int maxParticipants,
                 int registeredCount, String posterBase64, String createdBy, long createdAt) {
        this.eventId = eventId;
        this.title = title;
        this.description = description;
        this.category = category;
        this.date = date;
        this.time = time;
        this.venueName = venueName;
        this.latitude = latitude;
        this.longitude = longitude;
        this.organizerName = organizerName;
        this.organizerContact = organizerContact;
        this.maxParticipants = maxParticipants;
        this.registeredCount = registeredCount;
        this.posterBase64 = posterBase64;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
    }

    // --- Standard Getters and Setters ---

    public String getEventId() { return eventId; }
    public void setEventId(String eventId) { this.eventId = eventId; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public String getDate() { return date; }
    public void setDate(String date) { this.date = date; }

    public String getTime() { return time; }
    public void setTime(String time) { this.time = time; }

    public String getVenueName() { return venueName; }
    public void setVenueName(String venueName) { this.venueName = venueName; }

    public double getLatitude() { return latitude; }
    public void setLatitude(double latitude) { this.latitude = latitude; }

    public double getLongitude() { return longitude; }
    public void setLongitude(double longitude) { this.longitude = longitude; }

    public String getOrganizerName() { return organizerName; }
    public void setOrganizerName(String organizerName) { this.organizerName = organizerName; }

    public String getOrganizerContact() { return organizerContact; }
    public void setOrganizerContact(String organizerContact) { this.organizerContact = organizerContact; }

    public int getMaxParticipants() { return maxParticipants; }
    public void setMaxParticipants(int maxParticipants) { this.maxParticipants = maxParticipants; }

    public int getRegisteredCount() { return registeredCount; }
    public void setRegisteredCount(int registeredCount) { this.registeredCount = registeredCount; }

    public String getPosterBase64() { return posterBase64; }
    public void setPosterBase64(String posterBase64) { this.posterBase64 = posterBase64; }

    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }

    public long getCreatedAt() { return createdAt; }
    public void setCreatedAt(long createdAt) { this.createdAt = createdAt; }

    /**
     * Returns true if the event has reached or exceeded its participant quota.
     */
    public boolean isFull() {
        return maxParticipants > 0 && registeredCount >= maxParticipants;
    }
}
