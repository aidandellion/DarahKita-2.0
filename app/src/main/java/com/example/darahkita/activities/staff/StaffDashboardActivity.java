package com.example.darahkita.activities.staff;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import android.app.DatePickerDialog;
import java.text.SimpleDateFormat;
import java.util.Locale;

import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.core.content.ContextCompat;

import com.example.darahkita.R;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.firestore.Query;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class StaffDashboardActivity extends AppCompatActivity {

    private static final String[] BLOOD_TYPES = {"A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-"};

    private FirebaseFirestore db;
    private FirebaseAuth auth;
    private String staffCentreID;
    private String centreName;

    private TextView tvTodayDonors;
    private TextView tvPending, tvWaiting, tvInProgress;
    private TextView tvCentreName;  // Show centre name
    private CardView cardBloodAnnouncement;
    private TextView tvBloodAnnouncementText;
    private MaterialButton btnBroadcast;
    private LinearLayout llBloodStockRow;
    private LinearLayout llBroadcastContainer;

    private ListenerRegistration bookingListener;
    private ListenerRegistration stockListener;
    private ListenerRegistration eventListener;


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getTheme().applyStyle(R.style.ThemeOverlay_DarahKita_Staff, true); // red popups
        setContentView(R.layout.activity_staff_dashboard);

        db = FirebaseFirestore.getInstance();
        auth = FirebaseAuth.getInstance();

        initViews();
        fetchStaffCentreID();
        setupBottomNav();
        setupBroadcastButton();  // ← IS THIS HERE?
    }

    private void fetchStaffCentreID() {
        String currentUID = FirebaseAuth.getInstance().getCurrentUser().getUid();

        db.collection("users").document(currentUID).get()
                .addOnSuccessListener(doc -> {
                    staffCentreID = doc.getString("centreID");
                    Log.d("Dashboard", "Staff centre: " + staffCentreID);

                    if (staffCentreID != null) {
                        fetchCentreName();

                        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
                            listenToBookings();
                            listenToBloodStock();
                            listenToBroadcastEvents();
                        }, 3000);
                    }
                });
    }

    private void fetchCentreName() {
        db.collection("centre").document(staffCentreID).get()
                .addOnSuccessListener(doc -> {
                    centreName = doc.getString("name");
                    if (tvCentreName != null && centreName != null) {
                        tvCentreName.setText(centreName);
                    }
                })
                .addOnFailureListener(e -> {
                    Log.e("Dashboard", "Error fetching centre name: " + e.getMessage());
                });
    }

    // ─── Init Views ────────────────────────────────────────────────────────────

    private void initViews() {
        tvTodayDonors         = findViewById(R.id.tvTodayDonors);
        tvPending             = findViewById(R.id.tvPending);
        tvWaiting             = findViewById(R.id.tvWaiting);
        tvInProgress          = findViewById(R.id.tvInProgress);
        tvCentreName          = findViewById(R.id.tvCentreName);  // Add this
        cardBloodAnnouncement = findViewById(R.id.cardBloodAnnouncement);
        tvBloodAnnouncementText = findViewById(R.id.tvBloodAnnouncementText);
        llBloodStockRow       = findViewById(R.id.llBloodStockRow);
        llBroadcastContainer  = findViewById(R.id.llBroadcastContainer);
        btnBroadcast = findViewById(R.id.btnBroadcastStandalone);
    }

    // ─── Realtime listener: Booking ────────────────────────────────────────────

    private void listenToBookings() {
        if (staffCentreID == null) return;

        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        Timestamp startOfDay = new Timestamp(cal.getTime());

        cal.set(Calendar.HOUR_OF_DAY, 23);
        cal.set(Calendar.MINUTE, 59);
        cal.set(Calendar.SECOND, 59);
        Timestamp endOfDay = new Timestamp(cal.getTime());

        bookingListener = db.collection("booking")
                .whereEqualTo("centreID", staffCentreID)  // ← Filter by centre
                .whereGreaterThanOrEqualTo("bookingDate", startOfDay)
                .whereLessThanOrEqualTo("bookingDate", endOfDay)
                .addSnapshotListener((snapshots, e) -> {
                    if (e != null || snapshots == null) return;

                    int totalToday = 0;
                    int pending    = 0; // booked, not checked in yet
                    int waiting    = 0; // checked in, not screened yet
                    int inProgress = 0; // marked Eligible, donation not completed

                    for (QueryDocumentSnapshot doc : snapshots) {
                        totalToday++;

                        Boolean checkedIn = doc.getBoolean("checkedIn");
                        String status = doc.getString("status");

                        // Check-in does not change the status (it stays "Upcoming"), so use checkedIn
                        if (status != null && "Eligible".equalsIgnoreCase(status.trim())) {
                            inProgress++;
                        } else if (Boolean.TRUE.equals(checkedIn)) {
                            waiting++;
                        } else {
                            pending++;
                        }
                    }

                    tvTodayDonors.setText(String.valueOf(totalToday));
                    tvPending.setText(String.valueOf(pending));
                    tvWaiting.setText(String.valueOf(waiting));
                    tvInProgress.setText(String.valueOf(inProgress));
                });
    }

    // ─── Realtime listener: Blood Stock ────────────────────────────────────────

    private void listenToBloodStock() {
        if (staffCentreID == null) return;

        stockListener = db.collection("bloodStock")
                .whereEqualTo("centreID", staffCentreID)  // ← Filter by centre
                .addSnapshotListener((snapshots, e) -> {
                    if (e != null || snapshots == null) return;

                    Map<String, Boolean> lowStock = new HashMap<>();
                    for (QueryDocumentSnapshot doc : snapshots) {
                        lowStock.put(doc.getString("bloodType"), doc.getBoolean("outStock"));
                    }

                    // All 8 types in a fixed order, 4 per row. A type with no record counts as OK.
                    List<String> insufficientNames = new ArrayList<>();
                    LinearLayout row = null;
                    llBloodStockRow.removeAllViews();
                    for (int i = 0; i < BLOOD_TYPES.length; i++) {
                        if (i % 4 == 0) {
                            row = new LinearLayout(this);
                            llBloodStockRow.addView(row);
                        }
                        boolean low = Boolean.TRUE.equals(lowStock.get(BLOOD_TYPES[i]));
                        if (low) insufficientNames.add(BLOOD_TYPES[i]);
                        row.addView(makeStockTile(row, BLOOD_TYPES[i], low));
                    }

                    if (!insufficientNames.isEmpty()) {
                        cardBloodAnnouncement.setVisibility(View.VISIBLE);
                        tvBloodAnnouncementText.setText(
                                "Urgent: " + String.join(", ", insufficientNames) + " stock is low");
                    } else {
                        cardBloodAnnouncement.setVisibility(View.GONE);
                    }
                });
    }

    // ─── Realtime listener: Broadcast Events ─────────────────────────────────────

    private void listenToBroadcastEvents() {
        if (staffCentreID == null) return;

        eventListener = db.collection("event")
                .whereEqualTo("centreID", staffCentreID)  // ← Filter by centre
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .addSnapshotListener((snapshots, e) -> {
                    if (llBroadcastContainer != null) {
                        llBroadcastContainer.removeAllViews();
                    }

                    if (e != null) {
                        Toast.makeText(this, "Error loading events: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                        return;
                    }

                    if (snapshots == null || snapshots.isEmpty()) {
                        return;
                    }

                    for (QueryDocumentSnapshot doc : snapshots) {
                        String docId = doc.getId();
                        String name  = doc.getString("eventName");
                        String desc  = doc.getString("description");
                        String loc   = doc.getString("location");
                        String date  = doc.getString("eventDate");

                        View itemView = LayoutInflater.from(this).inflate(R.layout.item_staff_broadcast, llBroadcastContainer, false);

                        TextView tvTitle = itemView.findViewById(R.id.tvBroadcastTitle);
                        TextView tvInfo  = itemView.findViewById(R.id.tvBroadcastInfo);
                        MaterialButton btnDelete = itemView.findViewById(R.id.btnDeleteBroadcast);

                        tvTitle.setText(name != null ? name : "No Name");
                        tvInfo.setText((date != null ? date : "-") + ", " + (loc != null ? loc : "-")
                                + (desc != null && !desc.isEmpty() ? "\n" + desc : ""));

                        btnDelete.setOnClickListener(v -> {
                            // Only allow delete if staff's centre matches event's centre
                            String eventCentreID = doc.getString("centreID");
                            if (!staffCentreID.equals(eventCentreID)) {
                                Toast.makeText(this, "You can only delete events from your centre", Toast.LENGTH_SHORT).show();
                                return;
                            }

                            new AlertDialog.Builder(this)
                                    .setTitle("Delete Broadcast")
                                    .setMessage("Are you sure you want to delete this event broadcast?")
                                    .setPositiveButton("Yes, Delete", (dialog, which) -> {
                                        db.collection("event").document(docId).delete()
                                                .addOnSuccessListener(unused -> {
                                                    Toast.makeText(this, "Broadcast deleted successfully", Toast.LENGTH_SHORT).show();
                                                    if (llBroadcastContainer != null) {
                                                        llBroadcastContainer.removeView(itemView);
                                                    }
                                                })
                                                .addOnFailureListener(err -> {
                                                    Toast.makeText(this, "Delete failed: " + err.getMessage(), Toast.LENGTH_SHORT).show();
                                                });
                                    })
                                    .setNegativeButton("No", null)
                                    .show();
                        });

                        if (llBroadcastContainer != null) {
                            llBroadcastContainer.addView(itemView);
                        }
                    }
                });
    }

    // ─── Build stock tile ──────────────────────────────────────────────────────

    private View makeStockTile(LinearLayout row, String bloodType, boolean low) {
        View tile = LayoutInflater.from(this).inflate(R.layout.item_staff_stock_tile, row, false);
        TextView tvType = tile.findViewById(R.id.tvTileType);
        tvType.setText(bloodType);
        if (low) {
            TextView tvStatus = tile.findViewById(R.id.tvTileStatus);
            tile.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.staff_ui_red));
            tvType.setTextColor(Color.WHITE);
            tvStatus.setTextColor(Color.WHITE);
            tvStatus.setText("Low");
        }
        return tile;
    }

    // ─── Broadcast ─────────────────────────────────────────────────────────────

    private void setupBroadcastButton() {
        if (btnBroadcast != null) {
            btnBroadcast.setOnClickListener(v -> showBroadcastDialog());
        }
    }

    private void showBroadcastDialog() {
        View dialogView = LayoutInflater.from(this)
                .inflate(R.layout.dialog_broadcast_event, null);

        EditText etEventName   = dialogView.findViewById(R.id.etEventName);
        EditText etDescription = dialogView.findViewById(R.id.etDescription);
        EditText etEventDate   = dialogView.findViewById(R.id.etEventDate);

        etEventDate.setOnClickListener(v -> showDatePicker(etEventDate));

        BottomSheetDialog dialog = new BottomSheetDialog(this);
        dialog.setContentView(dialogView);
        dialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);

        dialogView.findViewById(R.id.btnBroadcastCancel).setOnClickListener(v -> dialog.dismiss());
        dialogView.findViewById(R.id.btnBroadcastSend).setOnClickListener(v -> {
            String name = etEventName.getText().toString().trim();
            String desc = etDescription.getText().toString().trim();
            String date = etEventDate.getText().toString().trim();

            if (name.isEmpty()) {
                etEventName.setError("Event name is required");
                etEventName.requestFocus();
                return;
            }
            if (desc.isEmpty()) {
                etDescription.setError("Description is required");
                etDescription.requestFocus();
                return;
            }
            if (date.isEmpty()) {
                Toast.makeText(this, "Please select an event date", Toast.LENGTH_SHORT).show();
                return;
            }

            // Location is auto-filled with the staff's centre name
            String loc = centreName != null ? centreName : staffCentreID;

            saveEventToFirestore(name, desc, loc, date);
            dialog.dismiss();
        });

        dialog.show();
    }

    private void showDatePicker(EditText targetField) {
        Calendar calendar = Calendar.getInstance();
        int year  = calendar.get(Calendar.YEAR);
        int month = calendar.get(Calendar.MONTH);
        int day   = calendar.get(Calendar.DAY_OF_MONTH);

        DatePickerDialog datePickerDialog = new DatePickerDialog(
                this,
                (view, selectedYear, selectedMonth, selectedDay) -> {
                    Calendar selected = Calendar.getInstance();
                    selected.set(selectedYear, selectedMonth, selectedDay);

                    SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault());
                    String formattedDate = sdf.format(selected.getTime());

                    targetField.setText(formattedDate);
                },
                year, month, day
        );

        // Optional: prevent picking past dates for events
        datePickerDialog.getDatePicker().setMinDate(System.currentTimeMillis() - 1000);

        datePickerDialog.show();
    }
    private void saveEventToFirestore(String name, String desc, String loc, String date) {
        String eventId = "E" + System.currentTimeMillis();

        Map<String, Object> eventData = new HashMap<>();
        eventData.put("centreID",      staffCentreID);  // ← Save with staff's centre
        eventData.put("eventName",     name);
        eventData.put("description",   desc);
        eventData.put("location",      loc);
        eventData.put("eventDate",     date);
        eventData.put("createdAt",     Timestamp.now());
        eventData.put("broadcastedAt", Timestamp.now());

        db.collection("event")
                .document(eventId)
                .set(eventData)
                .addOnSuccessListener(unused ->
                        Toast.makeText(this,
                                "Event \"" + name + "\" has been broadcast!",
                                Toast.LENGTH_LONG).show()
                )
                .addOnFailureListener(ex ->
                        Toast.makeText(this,
                                "Broadcast failed. Please try again.",
                                Toast.LENGTH_SHORT).show()
                );
    }

    // ─── Cleanup ───────────────────────────────────────────────────────────────

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (bookingListener != null) bookingListener.remove();
        if (stockListener != null) stockListener.remove();
        if (eventListener != null) eventListener.remove();
    }

    // ─── Bottom Nav ────────────────────────────────────────────────────────────

    private void setupBottomNav() {
        BottomNavigationView bottomNav = findViewById(R.id.bottomNavigation);
        bottomNav.setSelectedItemId(R.id.nav_dashboard);
        bottomNav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_dashboard) {
                overridePendingTransition(0, 0);
                return true;
            } else if (id == R.id.nav_queue) {
                startActivity(new Intent(this, QueueActivity.class));
                finish(); overridePendingTransition(0, 0); return true;
            } else if (id == R.id.nav_search) {
                startActivity(new Intent(this, SearchActivity.class));
                finish(); overridePendingTransition(0, 0); return true;
            } else if (id == R.id.nav_stock) {
                startActivity(new Intent(this, StockActivity.class));
                finish(); overridePendingTransition(0, 0); return true;
            } else if (id == R.id.nav_profile) {
                startActivity(new Intent(this, StaffProfileActivity.class));
                finish(); overridePendingTransition(0, 0); return true;
            }
            return false;
        });
    }
}