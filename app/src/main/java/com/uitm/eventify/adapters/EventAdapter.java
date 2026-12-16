package com.uitm.eventify.adapters;

import android.content.Context;
import android.location.Location;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.uitm.eventify.R;
import com.uitm.eventify.models.Event;
import com.uitm.eventify.utils.ImageUtils;
import com.uitm.eventify.utils.LocationUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * RecyclerView Adapter for the Home Discovery Feed (HomeFragment).
 *
 * Binds each Event object to item_event.xml, displaying:
 *   - Decoded Base64 poster (or default UiTM campus banner)
 *   - Category badge & live GPS distance badge (e.g., "0.6 km away")
 *   - Event title, date/time, venue, organiser, and live spots remaining
 */
public class EventAdapter extends RecyclerView.Adapter<EventAdapter.EventViewHolder> {

    /** Click callback forwarded to HomeFragment to open EventDetailActivity. */
    public interface OnEventClickListener {
        void onEventClick(Event event);
    }

    private final List<Event> events = new ArrayList<>();
    private final OnEventClickListener listener;
    // Last known user GPS location (nullable if location permission hasn't been granted yet)
    @Nullable
    private Location userLocation;

    public EventAdapter(OnEventClickListener listener) {
        this.listener = listener;
    }

    /** Replaces the currently displayed list (e.g., after search/category filtering) and redraws. */
    public void setEvents(List<Event> newEvents) {
        events.clear();
        if (newEvents != null) {
            events.addAll(newEvents);
        }
        notifyDataSetChanged();
    }

    /** Updates the user's GPS location so every card recalculates its distance badge. */
    public void setUserLocation(@Nullable Location location) {
        this.userLocation = location;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public EventViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_event, parent, false);
        return new EventViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull EventViewHolder holder, int position) {
        Event event = events.get(position);
        Context context = holder.itemView.getContext();

        // Populate text fields
        holder.tvTitle.setText(event.getTitle());
        holder.tvCategory.setText(!TextUtils.isEmpty(event.getCategory()) ? event.getCategory() : "Campus");
        holder.tvDateTime.setText(String.format(Locale.getDefault(), "%s • %s",
                safe(event.getDate()), safe(event.getTime())));
        holder.tvVenue.setText(safe(event.getVenueName()));
        holder.tvOrganizer.setText("By " + safe(event.getOrganizerName()));

        // Decode Base64 event poster safely with fallback banner
        ImageUtils.loadBase64OrPlaceholder(holder.ivPoster, event.getPosterBase64(), R.drawable.bg_campus_banner);

        // Show live GPS distance badge only when both user GPS and event coordinates are valid
        if (userLocation != null && (event.getLatitude() != 0.0 || event.getLongitude() != 0.0)) {
            String distText = LocationUtils.formatDistance(
                    userLocation.getLatitude(), userLocation.getLongitude(),
                    event.getLatitude(), event.getLongitude());
            holder.tvDistance.setText(distText);
            holder.tvDistance.setVisibility(View.VISIBLE);
        } else {
            holder.tvDistance.setVisibility(View.GONE);
        }

        // Style capacity badge red when FULL, green when spots remain
        int reg = Math.max(0, event.getRegisteredCount());
        int max = Math.max(0, event.getMaxParticipants());
        if (event.isFull()) {
            holder.tvSpots.setText(String.format(Locale.getDefault(), "FULL (%d/%d)", reg, max));
            holder.tvSpots.setBackgroundResource(R.drawable.bg_badge_red);
            holder.tvSpots.setTextColor(ContextCompat.getColor(context, R.color.status_full_text));
        } else {
            int remaining = Math.max(0, max - reg);
            holder.tvSpots.setText(String.format(Locale.getDefault(), "%d/%d • %d left", reg, max, remaining));
            holder.tvSpots.setBackgroundResource(R.drawable.bg_badge_green);
            holder.tvSpots.setTextColor(ContextCompat.getColor(context, R.color.status_attended_text));
        }

        // Handle card click to open EventDetailActivity
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onEventClick(event);
        });
    }

    @Override
    public int getItemCount() {
        return events.size();
    }

    private String safe(String s) {
        return s != null ? s : "";
    }

    /** Caches view references for smooth scrolling inside RecyclerView. */
    static class EventViewHolder extends RecyclerView.ViewHolder {
        ImageView ivPoster;
        TextView tvCategory, tvDistance, tvTitle, tvDateTime, tvVenue, tvOrganizer, tvSpots;

        EventViewHolder(@NonNull View itemView) {
            super(itemView);
            ivPoster = itemView.findViewById(R.id.ivEventPoster);
            tvCategory = itemView.findViewById(R.id.tvEventCategory);
            tvDistance = itemView.findViewById(R.id.tvEventDistance);
            tvTitle = itemView.findViewById(R.id.tvEventTitle);
            tvDateTime = itemView.findViewById(R.id.tvEventDateTime);
            tvVenue = itemView.findViewById(R.id.tvEventVenue);
            tvOrganizer = itemView.findViewById(R.id.tvEventOrganizer);
            tvSpots = itemView.findViewById(R.id.tvEventSpots);
        }
    }
}
