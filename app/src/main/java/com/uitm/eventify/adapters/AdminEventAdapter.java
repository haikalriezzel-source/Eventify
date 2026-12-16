package com.uitm.eventify.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.uitm.eventify.R;
import com.uitm.eventify.models.Event;
import com.uitm.eventify.utils.ImageUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * RecyclerView Adapter for the Organiser Dashboard (AdminManageFragment).
 *
 * Binds each campus Event to item_admin_event.xml with thumbnail poster, participant count,
 * and four management actions: Attendees, Scan QR, Edit, and Delete.
 */
public class AdminEventAdapter extends RecyclerView.Adapter<AdminEventAdapter.AdminEventViewHolder> {

    /** Callback interface handled by AdminManageFragment for all CRUD & QR actions. */
    public interface OnAdminEventActionListener {
        void onViewAttendees(Event event);
        void onScanQrForEvent(Event event);
        void onEditEvent(Event event);
        void onDeleteEvent(Event event);
    }

    private final List<Event> events = new ArrayList<>();
    private final OnAdminEventActionListener listener;

    public AdminEventAdapter(OnAdminEventActionListener listener) {
        this.listener = listener;
    }

    /** Replaces adapter dataset when Firebase /events updates in real time. */
    public void setEvents(List<Event> list) {
        events.clear();
        if (list != null) {
            events.addAll(list);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public AdminEventViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_admin_event, parent, false);
        return new AdminEventViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull AdminEventViewHolder holder, int position) {
        Event event = events.get(position);

        // Populate event summary metadata
        holder.tvTitle.setText(event.getTitle());
        holder.tvMeta.setText(String.format(Locale.getDefault(), "%s • %s • %s",
                safe(event.getDate()), safe(event.getTime()), safe(event.getVenueName())));
        holder.tvCount.setText(String.format(Locale.getDefault(), "%d / %d Registered",
                Math.max(0, event.getRegisteredCount()), Math.max(0, event.getMaxParticipants())));

        // Load thumbnail poster from Base64 or default banner
        ImageUtils.loadBase64OrPlaceholder(holder.ivThumb, event.getPosterBase64(), R.drawable.bg_campus_banner);

        // Connect action buttons
        holder.btnAttendees.setOnClickListener(v -> {
            if (listener != null) listener.onViewAttendees(event);
        });
        holder.btnScan.setOnClickListener(v -> {
            if (listener != null) listener.onScanQrForEvent(event);
        });
        holder.btnEdit.setOnClickListener(v -> {
            if (listener != null) listener.onEditEvent(event);
        });
        holder.btnDelete.setOnClickListener(v -> {
            if (listener != null) listener.onDeleteEvent(event);
        });
    }

    @Override
    public int getItemCount() {
        return events.size();
    }

    private String safe(String s) {
        return s != null ? s : "";
    }

    static class AdminEventViewHolder extends RecyclerView.ViewHolder {
        ImageView ivThumb;
        TextView tvTitle, tvMeta, tvCount;
        MaterialButton btnAttendees, btnScan, btnEdit, btnDelete;

        AdminEventViewHolder(@NonNull View itemView) {
            super(itemView);
            ivThumb = itemView.findViewById(R.id.ivAdminEventThumb);
            tvTitle = itemView.findViewById(R.id.tvAdminEventTitle);
            tvMeta = itemView.findViewById(R.id.tvAdminEventMeta);
            tvCount = itemView.findViewById(R.id.tvAdminEventCount);
            btnAttendees = itemView.findViewById(R.id.btnAdminEventAttendees);
            btnScan = itemView.findViewById(R.id.btnAdminEventScan);
            btnEdit = itemView.findViewById(R.id.btnAdminEventEdit);
            btnDelete = itemView.findViewById(R.id.btnAdminEventDelete);
        }
    }
}
