package com.uitm.eventify.utils;

import android.content.Context;

import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

/**
 * Centralized helper for accessing Firebase Authentication and Firebase Realtime Database paths.
 * Keeping all JSON node names here ensures every Activity and Fragment reads/writes to the exact
 * same database structure without typos:
 *   /users/<uid>
 *   /events/<eventId>
 *   /registrations/<eventId>/<studentUid>
 *   /userRegistrations/<studentUid>/<eventId>
 */
public final class FirebaseHelper {

    // Top-level Realtime Database node names
    public static final String NODE_USERS = "users";
    public static final String NODE_EVENTS = "events";
    public static final String NODE_REGISTRATIONS = "registrations";
    public static final String NODE_USER_REGISTRATIONS = "userRegistrations";

    // Private constructor prevents instantiating this static utility class
    private FirebaseHelper() {
    }

    /**
     * Checks whether FirebaseApp was initialized (i.e., app/google-services.json was present
     * during Gradle sync). Used in LoginActivity/RegisterActivity to show a friendly dialog
     * instead of crashing if someone runs the app before configuring Firebase.
     */
    public static boolean isFirebaseInitialized(Context context) {
        return context != null && !FirebaseApp.getApps(context).isEmpty();
    }

    /** Returns the singleton FirebaseAuth instance for login, registration, and logout. */
    public static FirebaseAuth getAuth() {
        return FirebaseAuth.getInstance();
    }

    /** Returns the currently logged-in FirebaseUser, or null if signed out. */
    public static FirebaseUser getCurrentUser() {
        return FirebaseAuth.getInstance().getCurrentUser();
    }

    /** Returns the current user's UID string, or null if no user is logged in. */
    public static String getCurrentUid() {
        FirebaseUser user = getCurrentUser();
        return user != null ? user.getUid() : null;
    }

    /** Returns the root reference of Firebase Realtime Database. */
    public static DatabaseReference getRootRef() {
        return FirebaseDatabase.getInstance().getReference();
    }

    /** Returns reference to /users */
    public static DatabaseReference getUsersRef() {
        return getRootRef().child(NODE_USERS);
    }

    /** Returns reference to /users/<uid> */
    public static DatabaseReference getUserRef(String uid) {
        return getUsersRef().child(uid);
    }

    /** Returns reference to /events */
    public static DatabaseReference getEventsRef() {
        return getRootRef().child(NODE_EVENTS);
    }

    /** Returns reference to /events/<eventId> */
    public static DatabaseReference getEventRef(String eventId) {
        return getEventsRef().child(eventId);
    }

    /** Returns reference to /registrations */
    public static DatabaseReference getRegistrationsRef() {
        return getRootRef().child(NODE_REGISTRATIONS);
    }

    /** Returns reference to /registrations/<eventId> (all attendees for one event) */
    public static DatabaseReference getEventRegistrationsRef(String eventId) {
        return getRegistrationsRef().child(eventId);
    }

    /** Returns reference to /registrations/<eventId>/<studentUid> (one student's ticket) */
    public static DatabaseReference getRegistrationRef(String eventId, String studentUid) {
        return getEventRegistrationsRef(eventId).child(studentUid);
    }

    /** Returns reference to /userRegistrations/<studentUid> (index of events a student joined) */
    public static DatabaseReference getUserRegistrationsRef(String studentUid) {
        return getRootRef().child(NODE_USER_REGISTRATIONS).child(studentUid);
    }
}
