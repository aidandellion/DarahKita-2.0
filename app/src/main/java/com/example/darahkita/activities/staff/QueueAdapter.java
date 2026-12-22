package com.example.darahkita.activities.staff;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;

import com.example.darahkita.R;
import com.example.darahkita.api.ApiClient;
import com.example.darahkita.api.ApiError;
import com.example.darahkita.api.StatusRequest;
import com.example.darahkita.api.StatusResponse;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.firestore.DocumentSnapshot;

import java.util.List;
import java.util.Map;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Today's queue for staff. Status changes go through the DarahKita API
 * (PATCH staff/bookings/{id}/status). The server checks the centre and the
 * allowed transition, and moves closed bookings to "donation" itself.
 */
public class QueueAdapter extends RecyclerView.Adapter<QueueAdapter.QueueViewHolder> {

    private static final String TAG = "QueueAdapter";

    private final Context context;
    private final List<DocumentSnapshot> bookingList;
    private final Map<String, String> fullnameMap;
    private final Map<String, String> bloodTypeMap;

    public QueueAdapter(Context context, List<DocumentSnapshot> bookingList,
                        Map<String, String> fullnameMap, Map<String, String> bloodTypeMap) {
        this.context = context;
        this.bookingList = bookingList;
        this.fullnameMap = fullnameMap;
        this.bloodTypeMap = bloodTypeMap;
    }

    @NonNull
    @Override
    public QueueViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_queue, parent, false);
        return new QueueViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull QueueViewHolder holder, int position) {
        DocumentSnapshot doc = bookingList.get(position);
        String userId = doc.getString("userID");

        String status = doc.getString("status");
        if (status == null || status.trim().isEmpty()) status = "Pending";

        String name = fullnameMap.getOrDefault(userId, "Unknown Donor");
        holder.tvDonorName.setText(name);
        holder.tvBlood.setText(bloodTypeMap.getOrDefault(userId, "N/A"));
        holder.tvStatus.setText(status.toUpperCase());
        holder.tvInitial.setText(initialOf(name));

        String timeslot = doc.getString("timeslot");
        holder.tvTimeslot.setText(timeslot != null ? timeslot : "-");

        holder.divider.setVisibility(position == 0 ? View.GONE : View.VISIBLE);
        holder.btnStatus.setEnabled(true);

        if (status.equalsIgnoreCase("Eligible")) {
            // Donor already passed eligibility check -> staff can now mark donation complete
            holder.btnStatus.setText("Complete");
            holder.btnStatus.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#2E7D32")));
            holder.btnStatus.setStrokeColor(ColorStateList.valueOf(Color.parseColor("#2E7D32")));
            holder.btnStatus.setTextColor(Color.WHITE);
            holder.btnStatus.setOnClickListener(v -> confirmCompleted(doc, holder));
        } else {
            // Default / Pending state -> staff decides eligibility
            holder.btnStatus.setText("Update");
            holder.btnStatus.setBackgroundTintList(ColorStateList.valueOf(Color.TRANSPARENT));
            holder.btnStatus.setStrokeColor(ColorStateList.valueOf(Color.parseColor("#C62828")));
            holder.btnStatus.setTextColor(Color.parseColor("#C62828"));
            holder.btnStatus.setOnClickListener(v -> showStatusOptions(doc, holder));
        }
    }

    private String initialOf(String name) {
        if (name == null || name.trim().isEmpty()) return "?";
        return name.trim().substring(0, 1).toUpperCase();
    }

    private void showStatusOptions(DocumentSnapshot doc, QueueViewHolder holder) {
        String[] options = {"Eligible", "Ineligible", "Absent"};
        new AlertDialog.Builder(context)
                .setTitle("Update donor status")
                .setItems(options, (dialog, which) -> {
                    switch (options[which]) {
                        case "Eligible":
                            updateStatus(doc, holder, "Eligible", null);
                            break;
                        case "Ineligible":
                            updateStatus(doc, holder, "Ineligible",
                                    "This donor is not eligible to donate (ineligible).");
                            break;
                        case "Absent":
                            updateStatus(doc, holder, "Absent",
                                    "This donor was absent for the appointment (absent).");
                            break;
                    }
                })
                .show();
    }

    private void confirmCompleted(DocumentSnapshot doc, QueueViewHolder holder) {
        new AlertDialog.Builder(context)
                .setTitle("Confirm")
                .setMessage("Mark this donor's donation process as complete?")
                .setPositiveButton("Yes", (dialog, which) ->
                        updateStatus(doc, holder, "Completed",
                                "The donation process has been successfully recorded (completed)."))
                .setNegativeButton("Cancel", null)
                .show();
    }

    /**
     * Sends the new status to the API.
     * Eligible: the booking stays in the queue (the Firestore listener refreshes it).
     * Completed / Ineligible / Absent: the server moves it to "donation", so it is removed from the list.
     */
    private void updateStatus(DocumentSnapshot doc, QueueViewHolder holder,
                              String newStatus, String popupMessage) {
        setLoading(holder, true);

        ApiClient.get().updateStatus(doc.getId(), new StatusRequest(newStatus))
                .enqueue(new Callback<StatusResponse>() {
                    @Override
                    public void onResponse(@NonNull Call<StatusResponse> call,
                                           @NonNull Response<StatusResponse> response) {
                        if (isContextGone()) return;

                        if (!response.isSuccessful()) {
                            setLoading(holder, false);
                            showError(ApiError.from(response), response.code());
                            return;
                        }

                        if ("Eligible".equals(newStatus)) {
                            setLoading(holder, false);
                            Toast.makeText(context, "Donor marked as eligible", Toast.LENGTH_SHORT).show();
                            return;
                        }

                        new AlertDialog.Builder(context)
                                .setTitle("Status updated")
                                .setMessage(popupMessage)
                                .setPositiveButton("OK", null)
                                .show();

                        removeFromList(doc.getId());
                    }

                    @Override
                    public void onFailure(@NonNull Call<StatusResponse> call, @NonNull Throwable t) {
                        if (isContextGone()) return;
                        Log.w(TAG, "updateStatus unreachable", t);
                        setLoading(holder, false);
                        Toast.makeText(context,
                                "Cannot reach the server. The first request can take up to a minute. Please try again.",
                                Toast.LENGTH_LONG).show();
                    }
                });
    }

    /** Disables the button while the request runs (the first call can take up to 60 s). */
    private void setLoading(QueueViewHolder holder, boolean loading) {
        if (loading) {
            holder.btnStatus.setEnabled(false);
            holder.btnStatus.setText("Updating...");
        } else {
            int position = holder.getAdapterPosition();
            if (position != RecyclerView.NO_POSITION) {
                notifyItemChanged(position); // re-binds the original button text and colour
            }
        }
    }

    /** Removes the booking by id, so the right row goes even if the list changed meanwhile. */
    private void removeFromList(String bookingId) {
        for (int i = 0; i < bookingList.size(); i++) {
            if (bookingList.get(i).getId().equals(bookingId)) {
                bookingList.remove(i);
                notifyItemRemoved(i);
                return;
            }
        }
    }

    private void showError(ApiError err, int httpCode) {
        String code = (err != null) ? err.error : null;
        String msg;
        if ("FORBIDDEN".equals(code)) {
            msg = "This booking belongs to another centre.";
        } else if ("BOOKING_NOT_FOUND".equals(code)) {
            msg = "This booking no longer exists. Someone else may have closed it.";
        } else if ("BAD_TRANSITION".equals(code)) {
            msg = "That status change is not allowed from the current status.";
        } else if ("BAD_STATUS".equals(code)) {
            msg = "App error: a wrong status value was sent.";
        } else if (err != null && err.message != null) {
            msg = err.message;
        } else {
            msg = "Could not update the status (HTTP " + httpCode + ").";
        }

        new AlertDialog.Builder(context)
                .setTitle("Update failed")
                .setMessage(msg)
                .setPositiveButton("OK", null)
                .show();
    }

    private boolean isContextGone() {
        if (context instanceof Activity) {
            Activity a = (Activity) context;
            return a.isFinishing() || a.isDestroyed();
        }
        return false;
    }

    @Override
    public int getItemCount() {
        return bookingList.size();
    }

    public static class QueueViewHolder extends RecyclerView.ViewHolder {
        TextView tvDonorName, tvBlood, tvStatus, tvInitial, tvTimeslot;
        View divider;
        MaterialButton btnStatus;

        public QueueViewHolder(@NonNull View itemView) {
            super(itemView);
            tvDonorName = itemView.findViewById(R.id.tvDonorName);
            tvBlood = itemView.findViewById(R.id.tvBlood);
            tvStatus = itemView.findViewById(R.id.tvStatus);
            tvInitial = itemView.findViewById(R.id.tvInitial);
            tvTimeslot = itemView.findViewById(R.id.tvTimeslot);
            divider = itemView.findViewById(R.id.divider);
            btnStatus = itemView.findViewById(R.id.btnStatus);
        }
    }
}