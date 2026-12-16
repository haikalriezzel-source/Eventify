package com.uitm.eventify.utils;

import com.google.firebase.database.DatabaseReference;
import com.uitm.eventify.models.Event;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Helper used by Admins ("Seed UiTM Events" button in AdminManageFragment) to populate
 * 5 realistic UiTM Shah Alam campus events across all 5 categories with accurate GPS coordinates.
 * Makes live demonstrations and map testing fast and repeatable.
 */
public final class SampleDataSeeder {

    /** Callback notifying the UI once Firebase batch insertion succeeds or fails. */
    public interface Callback {
        void onSuccess(int count);
        void onError(String error);
    }

    private SampleDataSeeder() {
    }

    /**
     * Generates 5 upcoming UiTM Shah Alam events (3 to 15 days from today) and writes them
     * to /events in a single atomic multi-path updateChildren() call.
     */
    public static void seedUitmEvents(String adminUid, Callback callback) {
        DatabaseReference eventsRef = FirebaseHelper.getEventsRef();
        long now = System.currentTimeMillis();
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

        List<Event> samples = new ArrayList<>();

        // Event 1: Academic @ KPPIM / FSKM
        samples.add(new Event(
                null,
                "UiTM Shah Alam Tech & AI Symposium 2026",
                "Join industry leaders and KPPIM lecturers for keynote talks, hands-on mobile & AI workshops, and student project showcases.",
                "Academic",
                addDays(dateFormat, 3),
                "09:00",
                "KPPIM / FSKM (Kompleks Al-Khawarizmi)",
                3.0715,
                101.5008,
                "Persatuan Sains Komputer (PERSAKA)",
                "03-55442000 • persaka@uitm.edu.my",
                150,
                0,
                "",
                adminUid,
                now
        ));

        // Event 2: Career @ DATC
        samples.add(new Event(
                null,
                "Graduate Career Fair & Resume Clinic",
                "Meet 40+ top Malaysian employers, attend mock interviews, and get instant feedback on your CV at DATC.",
                "Career",
                addDays(dateFormat, 6),
                "10:00",
                "Dewan Agung Tuanku Canselor (DATC)",
                3.0674,
                101.5015,
                "UiTM Career & Counselling Centre",
                "03-55443100 • career@uitm.edu.my",
                300,
                0,
                "",
                adminUid,
                now + 1
        ));

        // Event 3: Cultural @ Dewan Sri Budiman
        samples.add(new Event(
                null,
                "Malam Kebudayaan & Warisan UiTM",
                "An evening celebrating traditional Malay music, silat performance, theatre, and student cultural ensembles.",
                "Cultural",
                addDays(dateFormat, 9),
                "20:00",
                "Dewan Sri Budiman",
                3.0706,
                101.5042,
                "Kelab Kebudayaan UiTM Shah Alam",
                "03-55443200 • kebudayaan@uitm.edu.my",
                250,
                0,
                "",
                adminUid,
                now + 2
        ));

        // Event 4: Sports @ Pusat Sukan
        samples.add(new Event(
                null,
                "Inter-Faculty Futsal & Fun Run Challenge",
                "5km campus fun run and inter-faculty futsal tournament. E-certificates and merit points provided for all participants!",
                "Sports",
                addDays(dateFormat, 12),
                "07:30",
                "Pusat Sukan UiTM Shah Alam",
                3.0663,
                101.4990,
                "Majlis Sukan Pelajar UiTM",
                "03-55443300 • sukan@uitm.edu.my",
                200,
                0,
                "",
                adminUid,
                now + 3
        ));

        // Event 5: Club @ PTAR Library
        samples.add(new Event(
                null,
                "PTAR Research & Final Year Project Bootcamp",
                "Learn IEEE/APA citation tools, literature review strategies, and thesis formatting tips directly from PTAR librarians.",
                "Club",
                addDays(dateFormat, 15),
                "14:30",
                "Perpustakaan Tun Abdul Razak (PTAR)",
                3.0694,
                101.5048,
                "PTAR Academic Support Club",
                "03-55443700 • ptar@uitm.edu.my",
                80,
                0,
                "",
                adminUid,
                now + 4
        ));

        // Assign each sample a unique Firebase push key and batch-write all 5 together
        Map<String, Object> updates = new HashMap<>();
        for (Event event : samples) {
            String key = eventsRef.push().getKey();
            if (key != null) {
                event.setEventId(key);
                updates.put(key, event);
            }
        }

        eventsRef.updateChildren(updates)
                .addOnSuccessListener(unused -> {
                    if (callback != null) callback.onSuccess(updates.size());
                })
                .addOnFailureListener(e -> {
                    if (callback != null) callback.onError(e.getMessage());
                });
    }

    /** Helper returning a formatted YYYY-MM-DD date string N days in the future. */
    private static String addDays(SimpleDateFormat sdf, int days) {
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, days);
        return sdf.format(cal.getTime());
    }
}
