package com.uitm.eventify.models;

import java.io.Serializable;

/**
 * Data model representing a student's registration and QR attendance record for a specific event.
 *
 * Database path: /registrations/<eventId>/<studentUid>
 * Also indexed under /userRegistrations/<studentUid>/<eventId> = true for fast "My Events" lookup.
 */
public class Registration implements Serializable {

    // Unique registration reference ID generated via Firebase push()
    private String registrationId;
    // ID of the event registered for
    private String eventId;
    // Denormalized event summary fields so "My Events" loads quickly without extra DB joins
    private String eventTitle;
    private String eventDate;
    private String eventTime;
    private String venueName;
    // Student identity details shown on the QR ticket and Admin's Attendee List
    private String studentUid;
    private String studentName;
    private String studentId;
    // Encoded QR string format: "EVENTIFY|<eventId>|<studentUid>|<registrationId>"
    private String qrPayload;
    // Attendance lifecycle state: "Registered" (before scan) or "Attended" (after admin QR scan)
    private String status;
    // Epoch timestamp (ms) when student registered
    private long registeredAt;
    // Epoch timestamp (ms) when admin scanned QR ticket (0 if not yet attended)
    private long attendedAt;

    /**
     * Required empty constructor for Firebase Realtime Database deserialization.
     */
    public Registration() {
    }

    /**
     * Full constructor used when a student registers for an event in EventDetailActivity.
     */
    public Registration(String registrationId, String eventId, String eventTitle,
                        String eventDate, String eventTime, String venueName,
                        String studentUid, String studentName, String studentId,
                        String qrPayload, String status, long registeredAt, long attendedAt) {
        this.registrationId = registrationId;
        this.eventId = eventId;
        this.eventTitle = eventTitle;
        this.eventDate = eventDate;
        this.eventTime = eventTime;
        this.venueName = venueName;
        this.studentUid = studentUid;
        this.studentName = studentName;
        this.studentId = studentId;
        this.qrPayload = qrPayload;
        this.status = status;
        this.registeredAt = registeredAt;
        this.attendedAt = attendedAt;
    }

    // --- Standard Getters and Setters ---

    public String getRegistrationId() { return registrationId; }
    public void setRegistrationId(String registrationId) { this.registrationId = registrationId; }

    public String getEventId() { return eventId; }
    public void setEventId(String eventId) { this.eventId = eventId; }

    public String getEventTitle() { return eventTitle; }
    public void setEventTitle(String eventTitle) { this.eventTitle = eventTitle; }

    public String getEventDate() { return eventDate; }
    public void setEventDate(String eventDate) { this.eventDate = eventDate; }

    public String getEventTime() { return eventTime; }
    public void setEventTime(String eventTime) { this.eventTime = eventTime; }

    public String getVenueName() { return venueName; }
    public void setVenueName(String venueName) { this.venueName = venueName; }

    public String getStudentUid() { return studentUid; }
    public void setStudentUid(String studentUid) { this.studentUid = studentUid; }

    public String getStudentName() { return studentName; }
    public void setStudentName(String studentName) { this.studentName = studentName; }

    public String getStudentId() { return studentId; }
    public void setStudentId(String studentId) { this.studentId = studentId; }

    public String getQrPayload() { return qrPayload; }
    public void setQrPayload(String qrPayload) { this.qrPayload = qrPayload; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public long getRegisteredAt() { return registeredAt; }
    public void setRegisteredAt(long registeredAt) { this.registeredAt = registeredAt; }

    public long getAttendedAt() { return attendedAt; }
    public void setAttendedAt(long attendedAt) { this.attendedAt = attendedAt; }

    /**
     * Convenience helper returning true once the student's QR ticket has been verified by an Admin.
     */
    public boolean isAttended() {
        return "Attended".equalsIgnoreCase(status);
    }
}
