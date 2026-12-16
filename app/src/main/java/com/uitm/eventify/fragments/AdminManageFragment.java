package com.uitm.eventify.fragments;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;
import com.journeyapps.barcodescanner.ScanContract;
import com.journeyapps.barcodescanner.ScanOptions;
import com.uitm.eventify.R;
import com.uitm.eventify.activities.AttendeeListActivity;
import com.uitm.eventify.activities.CapturePortraitActivity;
import com.uitm.eventify.activities.CreateEditEventActivity;
import com.uitm.eventify.adapters.AdminEventAdapter;
import com.uitm.eventify.models.Event;
import com.uitm.eventify.models.Registration;
import com.uitm.eventify.utils.FirebaseHelper;
import com.uitm.eventify.utils.ImageUtils;
import com.uitm.eventify.utils.NetworkUtils;
import com.uitm.eventify.utils.QrUtils;
import com.uitm.eventify.utils.SampleDataSeeder;
import com.uitm.eventify.utils.VibrationHelper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Manage Tab — Event Organiser (Admin) CRUD Dashboard & QR Attendance Scanner (fragment_admin_manage.xml).
 *
 * Visible ONLY when the logged-in user's /users/<uid>/role == "admin".
 * Core capabilities:
 *   - Create (+ FAB), Edit, and Delete campus events (cascading cleanup of registrations).
 *   - Seed 5 realistic UiTM Shah Alam sample events with one click.
 *   - View live attendee rosters via AttendeeListActivity.
 *   - Launch ZXing Camera QR Scanner to verify student tickets, update status -> "Attended",
 *     record attendedAt timestamp, and provide haptic vibration + AlertDialog feedback.
 */
public class AdminManageFragment extends Fragment implements AdminEventAdapter.OnAdminEventActionListener {

    private RecyclerView rvAdminEvents;
    private ProgressBar pbAdmin;
    private LinearLayout layoutEmpty;
    private AdminEventAdapter adapter;

    // When scanning from a specific event card, stores that eventId to reject tickets from other events.
    // When scanning from the top "Scan QR" button, null allows verifying any Eventify event ticket.
    @Nullable
    private String expectedEventIdForScan = null;

    private DatabaseReference eventsRef;
    private ValueEventListener eventsListener;

    /** Requests runtime CAMERA permission before launching ZXing QR scanner. */
    private final ActivityResultLauncher<String> cameraPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    launchQrScanner();
                } else if (isAdded()) {
                    Toast.makeText(getContext(),
                            "Camera permission is required to scan student QR tickets.",
                            Toast.LENGTH_LONG).show();
                }
            });

    /** Receives the decoded QR string returned by ZXing's CapturePortraitActivity. */
    private final ActivityResultLauncher<ScanOptions> qrScanLauncher =
            registerForActivityResult(new ScanContract(), result -> {
                if (result.getContents() != null) {
                    verifyScannedQr(result.getContents());
                }
            });

    /** Receives a QR code image picked from the device Gallery and decodes it via BitmapLuminanceSource (Lab 9b). */
    private final ActivityResultLauncher<String> qrGalleryLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) {
                    decodeQrFromGalleryUri(uri);
                }
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_admin_manage, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        rvAdminEvents = view.findViewById(R.id.rvAdminEvents);
        pbAdmin = view.findViewById(R.id.pbAdmin);
        layoutEmpty = view.findViewById(R.id.layoutAdminEmpty);

        MaterialButton btnScanQr = view.findViewById(R.id.btnAdminScanQr);
        MaterialButton btnSeedSample = view.findViewById(R.id.btnSeedSampleEvents);
        FloatingActionButton fabCreate = view.findViewById(R.id.fabCreateEvent);

        adapter = new AdminEventAdapter(this);
        rvAdminEvents.setLayoutManager(new LinearLayoutManager(getContext()));
        rvAdminEvents.setAdapter(adapter);

        // Top dashboard Scan QR button lets Admin scan with Camera OR from Gallery (Lab 9b)
        btnScanQr.setOnClickListener(v -> {
            expectedEventIdForScan = null;
            showScanSourceDialog();
        });

        btnSeedSample.setOnClickListener(v -> confirmSeedSampleEvents());

        // "+" FAB opens CreateEditEventActivity in Create mode (no EXTRA_EVENT_ID)
        fabCreate.setOnClickListener(v -> {
            if (getContext() == null) return;
            startActivity(new Intent(getContext(), CreateEditEventActivity.class));
        });

        subscribeEvents();
    }

    /** Subscribes to /events in real time so changes appear immediately in the Admin dashboard. */
    private void subscribeEvents() {
        pbAdmin.setVisibility(View.VISIBLE);
        eventsRef = FirebaseHelper.getEventsRef();
        eventsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isAdded()) return;
                pbAdmin.setVisibility(View.GONE);
                List<Event> list = new ArrayList<>();
                for (DataSnapshot child : snapshot.getChildren()) {
                    Event event = child.getValue(Event.class);
                    if (event != null) {
                        if (event.getEventId() == null) {
                            event.setEventId(child.getKey());
                        }
                        list.add(event);
                    }
                }
                Collections.sort(list, (a, b) -> Long.compare(b.getCreatedAt(), a.getCreatedAt()));
                adapter.setEvents(list);
                layoutEmpty.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                if (!isAdded()) return;
                pbAdmin.setVisibility(View.GONE);
                Toast.makeText(getContext(), "Failed to load events.", Toast.LENGTH_SHORT).show();
            }
        };
        eventsRef.addValueEventListener(eventsListener);
    }

    /** Confirms and runs SampleDataSeeder to add 5 realistic UiTM Shah Alam events to Firebase. */
    private void confirmSeedSampleEvents() {
        if (getContext() == null) return;
        if (!NetworkUtils.requireNetworkOrToast(getContext())) return;

        new AlertDialog.Builder(getContext())
                .setTitle("Seed Sample UiTM Events")
                .setMessage("Add 5 realistic UiTM Shah Alam campus events (DATC, Dewan Sri Budiman, KPPIM/FSKM, Pusat Sukan, PTAR Library) to Firebase?")
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton("Seed Events", (d, which) -> {
                    String uid = FirebaseHelper.getCurrentUid();
                    if (uid == null) return;
                    pbAdmin.setVisibility(View.VISIBLE);
                    SampleDataSeeder.seedUitmEvents(uid, new SampleDataSeeder.Callback() {
                        @Override
                        public void onSuccess(int count) {
                            if (!isAdded()) return;
                            pbAdmin.setVisibility(View.GONE);
                            Toast.makeText(getContext(),
                                    count + " UiTM Shah Alam sample events added!", Toast.LENGTH_SHORT).show();
                        }

                        @Override
                        public void onError(String error) {
                            if (!isAdded()) return;
                            pbAdmin.setVisibility(View.GONE);
                            Toast.makeText(getContext(),
                                    "Seed failed: " + error, Toast.LENGTH_LONG).show();
                        }
                    });
                })
                .show();
    }

    // --- QR Code Attendance Scanning Flow (ZXing Camera & Gallery + Firebase + Haptics) ---

    /**
     * Presents a quick chooser dialog matching Lab 9b so Admins can verify a student's QR ticket
     * either live with the Camera or by picking a QR screenshot from the Gallery.
     */
    private void showScanSourceDialog() {
        if (getContext() == null) return;
        String[] options = {"Scan with Camera", "Scan QR from Gallery"};
        new AlertDialog.Builder(getContext())
                .setTitle("Verify Student Attendance QR")
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        requestCameraAndScan();
                    } else {
                        qrGalleryLauncher.launch("image/*");
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    /** Decodes a selected Gallery image using BitmapLuminanceSource & ZXing MultiFormatReader (Lab 9b). */
    private void decodeQrFromGalleryUri(Uri uri) {
        if (getContext() == null) return;
        Bitmap bitmap = ImageUtils.uriToBitmap(getContext(), uri);
        if (bitmap == null) {
            Toast.makeText(getContext(), "Unable to read selected image.", Toast.LENGTH_SHORT).show();
            return;
        }
        String decoded = QrUtils.decodeQrFromBitmap(bitmap);
        if (decoded == null) {
            VibrationHelper.vibrateError(getContext());
            showResultDialog("No QR Code Found",
                    "Could not detect a readable QR code in the selected gallery image.");
            return;
        }
        verifyScannedQr(decoded);
    }

    /** Checks CAMERA permission before opening the QR scanner. */
    private void requestCameraAndScan() {
        if (getContext() == null) return;
        if (ContextCompat.checkSelfPermission(getContext(), Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            launchQrScanner();
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
        }
    }

    /** Configures ZXing ScanOptions for QR-only portrait scanning and launches camera overlay. */
    private void launchQrScanner() {
        ScanOptions options = new ScanOptions();
        options.setDesiredBarcodeFormats(ScanOptions.QR_CODE);
        options.setPrompt("Align the student's Eventify QR Ticket inside the frame");
        options.setBeepEnabled(true);
        options.setBarcodeImageEnabled(false);
        options.setOrientationLocked(true);
        options.setCaptureActivity(CapturePortraitActivity.class);
        qrScanLauncher.launch(options);
    }

    /**
     * Validates a scanned QR string against Firebase Realtime Database:
     *   1. Verifies format "EVENTIFY|<eventId>|<studentUid>|<registrationId>".
     *   2. Checks event match (if scanning from a specific event card).
     *   3. Looks up /registrations/<eventId>/<studentUid> and checks registrationId match.
     *   4. Rejects already-attended tickets with a warning dialog.
     *   5. Marks valid tickets as "Attended" with timestamp, vibrates phone, and shows confirmation.
     */
    private void verifyScannedQr(String rawQr) {
        if (getContext() == null) return;
        if (!NetworkUtils.requireNetworkOrToast(getContext())) return;

        QrUtils.ParsedQrPayload parsed = QrUtils.parsePayload(rawQr);
        if (parsed == null) {
            VibrationHelper.vibrateError(getContext());
            showResultDialog("Invalid QR Code",
                    "This QR code is not a valid Eventify attendance pass.");
            return;
        }

        if (expectedEventIdForScan != null && !expectedEventIdForScan.equals(parsed.eventId)) {
            VibrationHelper.vibrateError(getContext());
            showResultDialog("Wrong Event Ticket",
                    "This ticket belongs to a different campus event.");
            return;
        }

        pbAdmin.setVisibility(View.VISIBLE);
        DatabaseReference regRef = FirebaseHelper.getRegistrationRef(parsed.eventId, parsed.studentUid);
        regRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isAdded()) return;
                pbAdmin.setVisibility(View.GONE);

                Registration reg = snapshot.getValue(Registration.class);
                if (reg == null || !parsed.registrationId.equals(reg.getRegistrationId())) {
                    VibrationHelper.vibrateError(getContext());
                    showResultDialog("Ticket Not Found",
                            "No matching registration record was found in Firebase for this QR code.");
                    return;
                }

                // Prevent duplicate check-ins
                if (reg.isAttended()) {
                    VibrationHelper.vibrateError(getContext());
                    showResultDialog("Already Checked In",
                            "Student: " + reg.getStudentName()
                                    + "\nStudent ID: " + reg.getStudentId()
                                    + "\nEvent: " + reg.getEventTitle()
                                    + "\n\nThis participant has already been marked as Attended.");
                    return;
                }

                // Mark attendance in Firebase Realtime Database
                Map<String, Object> updates = new HashMap<>();
                updates.put("status", "Attended");
                updates.put("attendedAt", System.currentTimeMillis());

                regRef.updateChildren(updates)
                        .addOnSuccessListener(unused -> {
                            if (!isAdded()) return;
                            VibrationHelper.vibrateSuccess(getContext());
                            showResultDialog("Check-In Verified ✓",
                                    "Attendance recorded successfully!\n\n"
                                            + "Student: " + reg.getStudentName() + "\n"
                                            + "Student ID: " + reg.getStudentId() + "\n"
                                            + "Event: " + reg.getEventTitle());
                        })
                        .addOnFailureListener(e -> {
                            if (!isAdded()) return;
                            VibrationHelper.vibrateError(getContext());
                            Toast.makeText(getContext(),
                                    "Failed to record attendance: " + e.getMessage(),
                                    Toast.LENGTH_LONG).show();
                        });
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                if (!isAdded()) return;
                pbAdmin.setVisibility(View.GONE);
                Toast.makeText(getContext(), "Verification failed: " + error.getMessage(),
                        Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void showResultDialog(String title, String message) {
        if (getContext() == null) return;
        new AlertDialog.Builder(getContext())
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(R.string.ok, null)
                .show();
    }

    // --- Per-Event Card Action Callbacks ---

    @Override
    public void onViewAttendees(Event event) {
        if (getContext() == null) return;
        Intent intent = new Intent(getContext(), AttendeeListActivity.class);
        intent.putExtra(AttendeeListActivity.EXTRA_EVENT_ID, event.getEventId());
        intent.putExtra(AttendeeListActivity.EXTRA_EVENT_TITLE, event.getTitle());
        startActivity(intent);
    }

    @Override
    public void onScanQrForEvent(Event event) {
        expectedEventIdForScan = event.getEventId();
        showScanSourceDialog();
    }

    @Override
    public void onEditEvent(Event event) {
        if (getContext() == null) return;
        Intent intent = new Intent(getContext(), CreateEditEventActivity.class);
        intent.putExtra(CreateEditEventActivity.EXTRA_EVENT_ID, event.getEventId());
        startActivity(intent);
    }

    @Override
    public void onDeleteEvent(Event event) {
        if (getContext() == null) return;
        if (!NetworkUtils.requireNetworkOrToast(getContext())) return;

        new AlertDialog.Builder(getContext())
                .setTitle("Delete Event")
                .setMessage("Permanently delete \"" + event.getTitle() + "\" and all of its attendee registrations?")
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton("Delete", (d, which) -> performDeleteEvent(event))
                .show();
    }

    /**
     * Performs a clean cascading delete in Firebase Realtime Database:
     * removes /events/<eventId>, /registrations/<eventId>, and every registered student's
     * /userRegistrations/<studentUid>/<eventId> entry in one atomic multi-path update.
     */
    private void performDeleteEvent(Event event) {
        String eventId = event.getEventId();
        if (eventId == null) return;

        pbAdmin.setVisibility(View.VISIBLE);
        FirebaseHelper.getEventRegistrationsRef(eventId)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        Map<String, Object> multiDelete = new HashMap<>();
                        multiDelete.put(FirebaseHelper.NODE_EVENTS + "/" + eventId, null);
                        multiDelete.put(FirebaseHelper.NODE_REGISTRATIONS + "/" + eventId, null);
                        for (DataSnapshot child : snapshot.getChildren()) {
                            String studentUid = child.getKey();
                            if (studentUid != null) {
                                multiDelete.put(FirebaseHelper.NODE_USER_REGISTRATIONS + "/" + studentUid + "/" + eventId, null);
                            }
                        }

                        FirebaseHelper.getRootRef().updateChildren(multiDelete)
                                .addOnSuccessListener(unused -> {
                                    if (!isAdded()) return;
                                    pbAdmin.setVisibility(View.GONE);
                                    Toast.makeText(getContext(), "Event deleted.", Toast.LENGTH_SHORT).show();
                                })
                                .addOnFailureListener(e -> {
                                    if (!isAdded()) return;
                                    pbAdmin.setVisibility(View.GONE);
                                    Toast.makeText(getContext(), "Delete failed: " + e.getMessage(),
                                            Toast.LENGTH_LONG).show();
                                });
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        if (isAdded()) pbAdmin.setVisibility(View.GONE);
                    }
                });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (eventsRef != null && eventsListener != null) {
            eventsRef.removeEventListener(eventsListener);
        }
    }
}
