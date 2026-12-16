package com.uitm.eventify.activities;

import android.graphics.Bitmap;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.ValueEventListener;
import com.uitm.eventify.R;
import com.uitm.eventify.models.Event;
import com.uitm.eventify.utils.FirebaseHelper;
import com.uitm.eventify.utils.ImageUtils;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Full-Screen Event Poster Viewer Activity (activity_poster_viewer.xml).
 *
 * Implements Lab 9a's Full Image View pattern cleanly:
 *   - Receives EXTRA_EVENT_ID via Intent (avoiding Android's Intent size limit for large Base64 strings).
 *   - Reads the event's Base64 poster & published timestamp from Firebase Realtime Database.
 *   - Decodes Base64 -> Bitmap and renders full-screen with fitCenter scaling.
 */
public class PosterViewerActivity extends AppCompatActivity {

    public static final String EXTRA_EVENT_ID = "extra_event_id";

    private ImageView ivFullPoster;
    private TextView tvPosterTitle, tvPosterCaption;
    private ProgressBar pbFullPoster;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_poster_viewer);

        ImageButton btnBack = findViewById(R.id.btnPosterBack);
        tvPosterTitle = findViewById(R.id.tvPosterTitle);
        tvPosterCaption = findViewById(R.id.tvPosterCaption);
        ivFullPoster = findViewById(R.id.ivFullPoster);
        pbFullPoster = findViewById(R.id.pbFullPoster);

        btnBack.setOnClickListener(v -> finish());

        String eventId = getIntent().getStringExtra(EXTRA_EVENT_ID);
        if (TextUtils.isEmpty(eventId)) {
            finish();
            return;
        }

        loadPosterFromFirebase(eventId);
    }

    /** Loads the selected event from Firebase RTDB and decodes its Base64 poster into full view. */
    private void loadPosterFromFirebase(String eventId) {
        pbFullPoster.setVisibility(View.VISIBLE);
        FirebaseHelper.getEventRef(eventId).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                pbFullPoster.setVisibility(View.GONE);
                Event event = snapshot.getValue(Event.class);
                if (event == null) {
                    Toast.makeText(PosterViewerActivity.this, "Poster unavailable.", Toast.LENGTH_SHORT).show();
                    finish();
                    return;
                }

                tvPosterTitle.setText(event.getTitle());

                Bitmap bitmap = ImageUtils.base64ToBitmap(event.getPosterBase64());
                if (bitmap != null) {
                    ivFullPoster.setImageBitmap(bitmap);
                } else {
                    ivFullPoster.setImageResource(R.drawable.bg_campus_banner);
                }

                // Format creation timestamp just like Lab 9a's "Taken on: dd/MM/yyyy HH:mm" footer
                String publishedDate = "";
                if (event.getCreatedAt() > 0) {
                    SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault());
                    publishedDate = " • Published: " + sdf.format(new Date(event.getCreatedAt()));
                }
                tvPosterCaption.setText(event.getVenueName() + publishedDate);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                pbFullPoster.setVisibility(View.GONE);
                Toast.makeText(PosterViewerActivity.this, "Failed to load poster.", Toast.LENGTH_SHORT).show();
            }
        });
    }
}
