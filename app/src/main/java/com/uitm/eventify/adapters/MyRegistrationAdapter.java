package com.uitm.eventify.adapters;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.uitm.eventify.R;
import com.uitm.eventify.models.Registration;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * RecyclerView Adapter for the "My Events" tab (MyEventsFragment).
 *
 * Displays each of the logged-in student's registered events (item_my_registration.xml)
 * with a live attendance status badge (Registered vs Attended) and three action buttons:
 *   1. QR Ticket  -> Opens QrTicketActivity
 *   2. Reminder   -> Schedules a local AlarmManager notification
 *   3. Cancel     -> Cancels registration (disabled once the student is already Checked In)
 */
public class MyRegistrationAdapter extends RecyclerView.Adapter<MyRegistrationAdapter.RegViewHolder> {

    /** Callback interface connecting card button taps back to MyEventsFragment. */
    public interface OnRegistrationActionListener {
        void onViewQr(Registration registration);
        void onSetReminder(Registration registration);
        void onCancelRegistration(Registration registration);
        void onOpenDetail(Registration registration);
    }

    private final List<Registration> items = new ArrayList<>();
    private final OnRegistrationActionListener listener;

    public MyRegistrationAdapter(OnRegistrationActionListener listener) {
        this.listener = listener;
    }

    /** Updates the list of student registrations whenever Firebase pushes real-time changes. */
    public void setRegistrations(List<Registration> registrations) {
        items.clear();
        if (registrations != null) {
            items.addAll(registrations);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public RegViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_my_registration, parent, false);
        return new RegViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull RegViewHolder holder, int position) {
        Registration reg = items.get(position);
        Context context = holder.itemView.getContext();

        // Bind basic event summary details
        holder.tvTitle.setText(reg.getEventTitle());
        holder.tvDateTime.setText(String.format(Locale.getDefault(), "%s • %s",
                safe(reg.getEventDate()), safe(reg.getEventTime())));
        holder.tvVenue.setText(safe(reg.getVenueName()));

        // Color-code live status badge: Green when Attended, Amber when Registered
        if (reg.isAttended()) {
            holder.tvStatusBadge.setText("Attended");
            holder.tvStatusBadge.setBackgroundResource(R.drawable.bg_badge_green);
            holder.tvStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.status_attended_text));
            // Prevent cancelling an event after attendance has already been verified
            holder.btnCancel.setEnabled(false);
            holder.btnCancel.setAlpha(0.45f);
        } else {
            holder.tvStatusBadge.setText("Registered");
            holder.tvStatusBadge.setBackgroundResource(R.drawable.bg_badge_amber);
            holder.tvStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.status_registered_text));
            holder.btnCancel.setEnabled(true);
            holder.btnCancel.setAlpha(1.0f);
        }

        // Wire card and button click listeners
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onOpenDetail(reg);
        });
        holder.btnViewQr.setOnClickListener(v -> {
            if (listener != null) listener.onViewQr(reg);
        });
        holder.btnSetReminder.setOnClickListener(v -> {
            if (listener != null) listener.onSetReminder(reg);
        });
        holder.btnCancel.setOnClickListener(v -> {
            if (listener != null) listener.onCancelRegistration(reg);
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    private String safe(String s) {
        return s != null ? s : "";
    }

    static class RegViewHolder extends RecyclerView.ViewHolder {
        TextView tvTitle, tvStatusBadge, tvDateTime, tvVenue;
        MaterialButton btnViewQr, btnSetReminder, btnCancel;

        RegViewHolder(@NonNull View itemView) {
            super(itemView);
            tvTitle = itemView.findViewById(R.id.tvRegEventTitle);
            tvStatusBadge = itemView.findViewById(R.id.tvRegStatusBadge);
            tvDateTime = itemView.findViewById(R.id.tvRegDateTime);
            tvVenue = itemView.findViewById(R.id.tvRegVenue);
            btnViewQr = itemView.findViewById(R.id.btnViewQrTicket);
            btnSetReminder = itemView.findViewById(R.id.btnSetReminder);
            btnCancel = itemView.findViewById(R.id.btnCancelReg);
        }
    }
}
