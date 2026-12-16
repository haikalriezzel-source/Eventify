package com.uitm.eventify.models;

/**
 * Data model representing an Eventify user account stored in Firebase Realtime Database.
 *
 * Database path: /users/<uid>
 * Supports two roles:
 *   - "student": Can discover events, view campus map, register, view QR tickets, and set reminders.
 *   - "admin"  : Event Organiser who also gets the Manage tab to create/edit/delete events and scan QR attendance.
 */
public class User {

    // Unique Firebase Authentication UID
    private String uid;
    // User's display name shown on profile and event attendee lists
    private String fullName;
    // UiTM Student or Staff ID (e.g., 2024123456)
    private String studentId;
    // Registered email address
    private String email;
    // Optional contact phone number
    private String phone;
    // Faculty or campus unit (e.g., KPPIM / FSKM)
    private String faculty;
    // Profile photo URL (populated automatically when signing in with Google)
    private String photoUrl;
    // Role controlling app access: "student" or "admin"
    private String role;

    /**
     * Empty no-argument constructor required by Firebase Realtime Database
     * to deserialize JSON snapshots into Java User objects.
     */
    public User() {
    }

    /**
     * Full constructor used when creating a new user profile during registration
     * or first-time Google Sign-In.
     */
    public User(String uid, String fullName, String studentId, String email,
                String phone, String faculty, String photoUrl, String role) {
        this.uid = uid;
        this.fullName = fullName;
        this.studentId = studentId;
        this.email = email;
        this.phone = phone;
        this.faculty = faculty;
        this.photoUrl = photoUrl;
        this.role = role;
    }

    // --- Standard Getters and Setters (field names must match Firebase JSON keys) ---

    public String getUid() { return uid; }
    public void setUid(String uid) { this.uid = uid; }

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }

    public String getStudentId() { return studentId; }
    public void setStudentId(String studentId) { this.studentId = studentId; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }

    public String getFaculty() { return faculty; }
    public void setFaculty(String faculty) { this.faculty = faculty; }

    public String getPhotoUrl() { return photoUrl; }
    public void setPhotoUrl(String photoUrl) { this.photoUrl = photoUrl; }

    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }

    /**
     * Helper method to check if this user has Event Organiser (admin) privileges.
     */
    public boolean isAdmin() {
        return "admin".equalsIgnoreCase(role);
    }
}
