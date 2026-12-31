package com.uitm.eventify.fragments;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.bumptech.glide.Glide;
import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInOptions;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;
import com.uitm.eventify.R;
import com.uitm.eventify.activities.LoginActivity;
import com.uitm.eventify.models.User;
import com.uitm.eventify.utils.FirebaseHelper;
import com.uitm.eventify.utils.NetworkUtils;

import java.util.HashMap;
import java.util.Map;

/**
 * Profile Tab — User Account Details, Participation Stats, Edit Profile & Logout (fragment_profile.xml).
 *
 * Key features:
 *   - Loads Google profile photo via Glide (with default vector avatar fallback).
 *   - Displays role badge ("STUDENT" vs "EVENT ORGANISER (ADMIN)").
 *   - Calculates live "Events Joined" and "Checked In" statistics from Firebase.
 *   - Allows editing Name, Student ID, Faculty, and Phone via a validated AlertDialog.
 *   - Logs out cleanly from both FirebaseAuth and GoogleSignIn after confirmation.
 */
public class ProfileFragment extends Fragment {

    private ImageView ivAvatar;
    private TextView tvName, tvRoleBadge, tvStatJoined, tvStatAttended;
    private TextView tvStudentId, tvEmail, tvFaculty, tvPhone;
    private View cardProfileStats;
    private ProgressBar pbProfile;
    private MaterialButton btnEditProfile, btnLogout;

    private User currentUserModel;
    private DatabaseReference userRef;
    private ValueEventListener userListener;
    private DatabaseReference userRegsRef;
    private ValueEventListener userRegsListener;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_profile, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        ivAvatar = view.findViewById(R.id.ivProfileAvatar);
        tvName = view.findViewById(R.id.tvProfileName);
        tvRoleBadge = view.findViewById(R.id.tvProfileRoleBadge);
        tvStatJoined = view.findViewById(R.id.tvStatJoined);
        tvStatAttended = view.findViewById(R.id.tvStatAttended);
        tvStudentId = view.findViewById(R.id.tvProfileStudentId);
        tvEmail = view.findViewById(R.id.tvProfileEmail);
        tvFaculty = view.findViewById(R.id.tvProfileFaculty);
        tvPhone = view.findViewById(R.id.tvProfilePhone);
        cardProfileStats = view.findViewById(R.id.cardProfileStats);
        pbProfile = view.findViewById(R.id.pbProfile);
        btnEditProfile = view.findViewById(R.id.btnEditProfile);
        btnLogout = view.findViewById(R.id.btnLogout);

        btnEditProfile.setOnClickListener(v -> showEditProfileDialog());
        btnLogout.setOnClickListener(v -> showLogoutConfirmation());

        String uid = FirebaseHelper.getCurrentUid();
        if (uid != null) {
            loadProfile(uid);
            loadStats(uid);
        }
    }

    /** Subscribes to /users/<uid> so profile edits reflect instantly in the UI. */
    private void loadProfile(String uid) {
        pbProfile.setVisibility(View.VISIBLE);
        userRef = FirebaseHelper.getUserRef(uid);
        userListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isAdded()) return;
                pbProfile.setVisibility(View.GONE);
                currentUserModel = snapshot.getValue(User.class);
                if (currentUserModel != null) {
                    bindUser(currentUserModel);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                if (!isAdded()) return;
                pbProfile.setVisibility(View.GONE);
                Toast.makeText(getContext(), "Failed to load profile.", Toast.LENGTH_SHORT).show();
            }
        };
        userRef.addValueEventListener(userListener);
    }

    /** Populates profile text views, role badge styling, and Glide avatar image. */
    private void bindUser(User user) {
        tvName.setText(!TextUtils.isEmpty(user.getFullName()) ? user.getFullName() : "UiTM User");
        tvStudentId.setText(!TextUtils.isEmpty(user.getStudentId()) ? user.getStudentId() : "Not set");
        tvEmail.setText(!TextUtils.isEmpty(user.getEmail()) ? user.getEmail() : "-");
        tvFaculty.setText(!TextUtils.isEmpty(user.getFaculty()) ? user.getFaculty() : "Not set");
        tvPhone.setText(!TextUtils.isEmpty(user.getPhone()) ? user.getPhone() : "Not set");

        if (user.isAdmin()) {
            tvRoleBadge.setText("EVENT ORGANISER (ADMIN)");
            tvRoleBadge.setBackgroundResource(R.drawable.bg_badge_gold);
            // Hide student-only participation stats card for Admin accounts
            if (cardProfileStats != null) cardProfileStats.setVisibility(View.GONE);
        } else {
            tvRoleBadge.setText("STUDENT");
            tvRoleBadge.setBackgroundResource(R.drawable.bg_badge_purple);
            if (cardProfileStats != null) cardProfileStats.setVisibility(View.VISIBLE);
        }

        // Load Google profile picture cleanly using Glide, falling back to default vector icon
        if (!TextUtils.isEmpty(user.getPhotoUrl())) {
            Glide.with(this)
                    .load(user.getPhotoUrl())
                    .placeholder(R.drawable.ic_person_avatar)
                    .error(R.drawable.ic_person_avatar)
                    .circleCrop()
                    .into(ivAvatar);
        } else {
            ivAvatar.setImageResource(R.drawable.ic_person_avatar);
        }
    }

    /** Counts total joined events and how many of them have status == "Attended". */
    private void loadStats(String uid) {
        userRegsRef = FirebaseHelper.getUserRegistrationsRef(uid);
        userRegsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isAdded()) return;
                long totalJoined = snapshot.getChildrenCount();
                tvStatJoined.setText(String.valueOf(totalJoined));

                if (totalJoined == 0) {
                    tvStatAttended.setText("0");
                    return;
                }

                // Check attendance status for each joined event and display total once all respond
                final int[] attendedCounter = {0};
                final int[] remaining = {(int) totalJoined};
                for (DataSnapshot child : snapshot.getChildren()) {
                    String eventId = child.getKey();
                    if (eventId == null) {
                        remaining[0]--;
                        continue;
                    }
                    FirebaseHelper.getRegistrationRef(eventId, uid).child("status")
                            .addListenerForSingleValueEvent(new ValueEventListener() {
                                @Override
                                public void onDataChange(@NonNull DataSnapshot statusSnap) {
                                    if (!isAdded()) return;
                                    String status = statusSnap.getValue(String.class);
                                    if ("Attended".equalsIgnoreCase(status)) {
                                        attendedCounter[0]++;
                                    }
                                    remaining[0]--;
                                    if (remaining[0] <= 0) {
                                        tvStatAttended.setText(String.valueOf(attendedCounter[0]));
                                    }
                                }

                                @Override
                                public void onCancelled(@NonNull DatabaseError error) {
                                    remaining[0]--;
                                    if (isAdded() && remaining[0] <= 0) {
                                        tvStatAttended.setText(String.valueOf(attendedCounter[0]));
                                    }
                                }
                            });
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
            }
        };
        userRegsRef.addValueEventListener(userRegsListener);
    }

    /**
     * Opens dialog_edit_profile.xml inside an AlertDialog with setError() input validation.
     * Overrides the positive button click listener in setOnShowListener so validation errors
     * keep the dialog open instead of dismissing prematurely.
     */
    private void showEditProfileDialog() {
        if (getContext() == null) return;
        View dialogView = LayoutInflater.from(getContext()).inflate(R.layout.dialog_edit_profile, null);
        TextInputEditText etFullName = dialogView.findViewById(R.id.etEditFullName);
        TextInputEditText etStudentId = dialogView.findViewById(R.id.etEditStudentId);
        TextInputEditText etFaculty = dialogView.findViewById(R.id.etEditFaculty);
        TextInputEditText etPhone = dialogView.findViewById(R.id.etEditPhone);

        // Pre-fill dialog fields with current user profile data (keep blank if placeholder "Not set")
        if (currentUserModel != null) {
            etFullName.setText(currentUserModel.getFullName());
            String sid = currentUserModel.getStudentId();
            etStudentId.setText(sid != null && !"Not set".equalsIgnoreCase(sid.trim()) ? sid : "");
            etFaculty.setText(currentUserModel.getFaculty());
            etPhone.setText(currentUserModel.getPhone());
        }

        AlertDialog dialog = new AlertDialog.Builder(getContext())
                .setTitle("Edit Profile")
                .setView(dialogView)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String fullName = etFullName.getText() != null ? etFullName.getText().toString().trim() : "";
            String studentId = etStudentId.getText() != null ? etStudentId.getText().toString().trim() : "";
            String faculty = etFaculty.getText() != null ? etFaculty.getText().toString().trim() : "";
            String phone = etPhone.getText() != null ? etPhone.getText().toString().trim() : "";

            // Validate required inputs
            boolean valid = true;
            if (TextUtils.isEmpty(fullName)) {
                etFullName.setError("Full name is required");
                valid = false;
            } else {
                etFullName.setError(null);
            }
            if (TextUtils.isEmpty(studentId)) {
                etStudentId.setError("Student / Staff ID is required");
                valid = false;
            } else {
                etStudentId.setError(null);
            }

            if (!valid) return;
            if (!NetworkUtils.requireNetworkOrToast(getContext())) return;

            String uid = FirebaseHelper.getCurrentUid();
            if (uid == null) return;

            // Update only the editable profile fields in Firebase Realtime Database
            Map<String, Object> updates = new HashMap<>();
            updates.put("fullName", fullName);
            updates.put("studentId", studentId);
            updates.put("faculty", faculty);
            updates.put("phone", phone);

            FirebaseHelper.getUserRef(uid).updateChildren(updates)
                    .addOnSuccessListener(unused -> {
                        dialog.dismiss();
                        if (isAdded()) {
                            Toast.makeText(getContext(), "Profile updated!", Toast.LENGTH_SHORT).show();
                        }
                    })
                    .addOnFailureListener(e -> {
                        if (isAdded()) {
                            Toast.makeText(getContext(), "Update failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                        }
                    });
        }));
        dialog.show();
    }

    /** Displays a confirmation AlertDialog before logging the user out. */
    private void showLogoutConfirmation() {
        if (getContext() == null) return;
        new AlertDialog.Builder(getContext())
                .setTitle("Logout")
                .setMessage("Are you sure you want to log out of Eventify?")
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton("Logout", (d, which) -> performLogout())
                .show();
    }

    /** Signs out of FirebaseAuth & GoogleSignIn, then clears backstack back to LoginActivity. */
    private void performLogout() {
        FirebaseHelper.getAuth().signOut();
        if (getContext() != null) {
            GoogleSignInOptions gso = new GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN).build();
            GoogleSignIn.getClient(getContext(), gso).signOut();
            Toast.makeText(getContext(), "Logged out successfully.", Toast.LENGTH_SHORT).show();
            Intent intent = new Intent(getContext(), LoginActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (userRef != null && userListener != null) {
            userRef.removeEventListener(userListener);
        }
        if (userRegsRef != null && userRegsListener != null) {
            userRegsRef.removeEventListener(userRegsListener);
        }
    }
}
