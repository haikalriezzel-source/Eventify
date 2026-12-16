package com.uitm.eventify.activities;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Patterns;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.auth.FirebaseUser;
import com.uitm.eventify.R;
import com.uitm.eventify.models.User;
import com.uitm.eventify.utils.FirebaseHelper;
import com.uitm.eventify.utils.NetworkUtils;

/**
 * User Registration Activity (activity_register.xml).
 *
 * Creates a new Firebase Auth email/password account and immediately writes the corresponding
 * User profile node to Firebase Realtime Database at /users/<uid>.
 * Includes a Student / Event Organiser (Admin) role selector so both user roles can be
 * demonstrated smoothly during ICT602 project evaluation.
 */
public class RegisterActivity extends AppCompatActivity {

    private TextInputEditText etFullName, etStudentId, etEmail, etPassword, etConfirmPassword;
    private RadioGroup rgRole;
    private MaterialButton btnRegister;
    private ProgressBar pbRegister;
    private TextView tvGoLogin;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);

        etFullName = findViewById(R.id.etRegFullName);
        etStudentId = findViewById(R.id.etRegStudentId);
        etEmail = findViewById(R.id.etRegEmail);
        etPassword = findViewById(R.id.etRegPassword);
        etConfirmPassword = findViewById(R.id.etRegConfirmPassword);
        rgRole = findViewById(R.id.rgRole);
        btnRegister = findViewById(R.id.btnRegister);
        pbRegister = findViewById(R.id.pbRegister);
        tvGoLogin = findViewById(R.id.tvGoLogin);

        btnRegister.setOnClickListener(v -> attemptRegister());
        tvGoLogin.setOnClickListener(v -> finish());
    }

    /** Validates all registration inputs, creates the Firebase Auth user, and saves /users/<uid>. */
    private void attemptRegister() {
        String fullName = getText(etFullName);
        String studentId = getText(etStudentId);
        String email = getText(etEmail);
        String password = getText(etPassword);
        String confirmPassword = getText(etConfirmPassword);

        // 1. Validate every form field with inline setError() feedback
        boolean valid = true;

        if (TextUtils.isEmpty(fullName)) {
            etFullName.setError("Full name is required");
            valid = false;
        } else {
            etFullName.setError(null);
        }

        if (TextUtils.isEmpty(studentId)) {
            etStudentId.setError("UiTM Student / Staff ID is required");
            valid = false;
        } else {
            etStudentId.setError(null);
        }

        if (TextUtils.isEmpty(email)) {
            etEmail.setError("Email is required");
            valid = false;
        } else if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            etEmail.setError("Enter a valid email address");
            valid = false;
        } else {
            etEmail.setError(null);
        }

        if (TextUtils.isEmpty(password)) {
            etPassword.setError("Password is required");
            valid = false;
        } else if (password.length() < 6) {
            etPassword.setError("Password must be at least 6 characters");
            valid = false;
        } else {
            etPassword.setError(null);
        }

        if (TextUtils.isEmpty(confirmPassword)) {
            etConfirmPassword.setError("Please confirm your password");
            valid = false;
        } else if (!password.equals(confirmPassword)) {
            etConfirmPassword.setError("Passwords do not match");
            valid = false;
        } else {
            etConfirmPassword.setError(null);
        }

        if (!valid) return;

        // 2. Verify Firebase config and internet connectivity
        if (!FirebaseHelper.isFirebaseInitialized(this)) {
            new AlertDialog.Builder(this)
                    .setTitle("Firebase Not Configured")
                    .setMessage("Place google-services.json into Eventify/app/google-services.json, Sync Gradle, and re-run the app.")
                    .setPositiveButton(R.string.ok, null)
                    .show();
            return;
        }
        if (!NetworkUtils.requireNetworkOrToast(this)) return;

        // 3. Determine selected role ("student" or "admin")
        String role = (rgRole.getCheckedRadioButtonId() == R.id.rbAdmin) ? "admin" : "student";

        setLoading(true);
        // 4. Create account in Firebase Authentication
        FirebaseHelper.getAuth().createUserWithEmailAndPassword(email, password)
                .addOnSuccessListener(authResult -> {
                    FirebaseUser fbUser = authResult.getUser();
                    if (fbUser == null) {
                        setLoading(false);
                        return;
                    }
                    // 5. Save full User profile object into Realtime Database at /users/<uid>
                    String uid = fbUser.getUid();
                    User user = new User(
                            uid,
                            fullName,
                            studentId,
                            email,
                            "",
                            "UiTM Shah Alam",
                            "",
                            role
                    );
                    FirebaseHelper.getUserRef(uid).setValue(user)
                            .addOnSuccessListener(unused -> {
                                setLoading(false);
                                Toast.makeText(this, "Account created! Welcome to Eventify.", Toast.LENGTH_SHORT).show();
                                Intent intent = new Intent(this, MainActivity.class);
                                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                                startActivity(intent);
                                finish();
                            })
                            .addOnFailureListener(e -> {
                                setLoading(false);
                                Toast.makeText(this, "Failed to save profile: " + e.getMessage(), Toast.LENGTH_LONG).show();
                            });
                })
                .addOnFailureListener(e -> {
                    setLoading(false);
                    Toast.makeText(this, "Registration failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
    }

    private void setLoading(boolean loading) {
        pbRegister.setVisibility(loading ? View.VISIBLE : View.GONE);
        btnRegister.setEnabled(!loading);
    }

    private String getText(TextInputEditText editText) {
        return editText.getText() != null ? editText.getText().toString().trim() : "";
    }
}
