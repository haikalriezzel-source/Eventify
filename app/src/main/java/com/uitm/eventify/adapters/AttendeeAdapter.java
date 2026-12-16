package com.uitm.eventify.adapters;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.uitm.eventify.R;
import com.uitm.eventify.models.Registration;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * RecyclerView Adapter for AttendeeListActivity.
 *
 * Displays every student registered for a specific campus event (item_attendee.xml),
 * showing Student Name, UiTM Student ID, timestamp, and a live Registered / Attended badge.
 */
public class AttendeeAdapter extends RecyclerView.Adapter<AttendeeAdapter.AttendeeViewHolder> {

    private final List<Registration> attendees = new ArrayList<>();
    // Human-readable timestamp formatter for registration or check-in time
    private final SimpleDateFormat timeFormat =
            new SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault());

    /** Replaces the attendee roster when Firebase emits real-time updates (e.g., after a QR scan). */
    public void setAttendees(List<Registration> list) {
        attendees.clear();
        if (list != null) {
            attendees.addAll(list);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public AttendeeViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_attendee, parent, false);
        return new AttendeeViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull AttendeeViewHolder holder, int position) {
        Registration reg = attendees.get(position);
        Context context = holder.itemView.getContext();

        holder.tvName.setText(reg.getStudentName() != null ? reg.getStudentName() : "Student");
        holder.tvStudentId.setText("ID: " + (reg.getStudentId() != null ? reg.getStudentId() : "-"));

        // Show Attended (green) with check-in timestamp, or Registered (amber) with booking timestamp
        if (reg.isAttended()) {
            holder.tvStatus.setText("Attended");
            holder.tvStatus.setBackgroundResource(R.drawable.bg_badge_green);
            holder.tvStatus.setTextColor(ContextCompat.getColor(context, R.color.status_attended_text));
            String checkedTime = reg.getAttendedAt() > 0
                    ? "Checked in: " + timeFormat.format(new Date(reg.getAttendedAt()))
                    : "Checked in";
            holder.tvTimestamp.setText(checkedTime);
        } else {
            holder.tvStatus.setText("Registered");
            holder.tvStatus.setBackgroundResource(R.drawable.bg_badge_amber);
            holder.tvStatus.setTextColor(ContextCompat.getColor(context, R.color.status_registered_text));
            String regTime = reg.getRegisteredAt() > 0
                    ? "Registered: " + timeFormat.format(new Date(reg.getRegisteredAt()))
                    : "Registered";
            holder.tvTimestamp.setText(regTime);
        }
    }

    @Override
    public int getItemCount() {
        return attendees.size();
    }

    static class AttendeeViewHolder extends RecyclerView.ViewHolder {
        TextView tvName, tvStudentId, tvTimestamp, tvStatus;

        AttendeeViewHolder(@NonNull View itemView) {
            super(itemView);
            tvName = itemView.findViewById(R.id.tvAttendeeName);
            tvStudentId = itemView.findViewById(R.id.tvAttendeeStudentId);
            tvTimestamp = itemView.findViewById(R.id.tvAttendeeTimestamp);
            tvStatus = itemView.findViewById(R.id.tvAttendeeStatus);
        }
    }
}
