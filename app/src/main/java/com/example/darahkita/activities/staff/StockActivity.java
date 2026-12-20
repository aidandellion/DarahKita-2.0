package com.example.darahkita.activities.staff;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.util.Log;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.example.darahkita.R;
import com.example.darahkita.api.ApiClient;
import com.example.darahkita.api.ApiError;
import com.example.darahkita.api.StockRequest;
import com.example.darahkita.api.StockResponse;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.HashMap;
import java.util.Map;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Blood stock screen for staff. Reads stock live from Firestore.
 * Changes go through the DarahKita API (PUT staff/stock), which writes the same
 * bloodStock/{centreID}_{OMinus} doc and sends the push alert when insufficient.
 */
public class StockActivity extends AppCompatActivity {

    private static final String TAG = "StockActivity";
    private FirebaseFirestore db;
    private FirebaseAuth auth;
    private ListenerRegistration stockListener;

    // Dynamic centreID from logged-in staff
    private String staffCentreID;

    // Blood type list — ikut urutan
    private final String[] BLOOD_TYPES = {"A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-"};

    // View arrays — ikut urutan sama macam BLOOD_TYPES
    private TextView[] tvStatus;
    private MaterialButton[] btnToggle;

    // State semasa — true = outStock (insufficient), false = sufficient
    private boolean[] outStockState;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_stock);

        db = FirebaseFirestore.getInstance();
        auth = FirebaseAuth.getInstance();
        outStockState = new boolean[8];

        initViews();
        fetchStaffCentreID();
        setupBottomNav();

        // ⚠️ TEMPORARY — run once to clean up bad trailing-space docs, then remove this line
        cleanupBadBloodStockDocs();
    }

    /**
     * Fetch staff's centreID from user profile
     */
    private void fetchStaffCentreID() {
        String currentUID = auth.getCurrentUser().getUid();

        db.collection("users").document(currentUID).get()
                .addOnSuccessListener(doc -> {
                    String rawCentreID = doc.getString("centreID");
                    staffCentreID = rawCentreID != null ? rawCentreID.trim() : null;
                    Log.d(TAG, "Staff centre: " + staffCentreID);

                    if (staffCentreID != null) {
                        loadAllStockStatus();  // Only load after getting centreID
                    } else {
                        Toast.makeText(this, "Centre ID not found", Toast.LENGTH_SHORT).show();
                    }
                })
                .addOnFailureListener(e -> {
                    Toast.makeText(this, "Error fetching centre: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
    }

    private void initViews() {
        tvStatus = new TextView[]{
                findViewById(R.id.tvStatusAPlus),
                findViewById(R.id.tvStatusAMinus),
                findViewById(R.id.tvStatusBPlus),
                findViewById(R.id.tvStatusBMinus),
                findViewById(R.id.tvStatusABPlus),
                findViewById(R.id.tvStatusABMinus),
                findViewById(R.id.tvStatusOPlus),
                findViewById(R.id.tvStatusOMinus)
        };

        btnToggle = new MaterialButton[]{
                findViewById(R.id.btnToggleAPlus),
                findViewById(R.id.btnToggleAMinus),
                findViewById(R.id.btnToggleBPlus),
                findViewById(R.id.btnToggleBMinus),
                findViewById(R.id.btnToggleABPlus),
                findViewById(R.id.btnToggleABMinus),
                findViewById(R.id.btnToggleOPlus),
                findViewById(R.id.btnToggleOMinus)
        };

        // Setup click listener untuk setiap toggle
        for (int i = 0; i < btnToggle.length; i++) {
            final int idx = i;
            btnToggle[i].setOnClickListener(v -> toggleStock(idx));
        }
    }

    /**
     * Load semua stock status dari Firestore dengan real-time listener (read only)
     */
    private void loadAllStockStatus() {
        if (staffCentreID == null) {
            Toast.makeText(this, "Centre ID not available", Toast.LENGTH_SHORT).show();
            return;
        }

        stockListener = db.collection("bloodStock")
                .whereEqualTo("centreID", staffCentreID)
                .addSnapshotListener((querySnapshot, e) -> {
                    if (e != null) {
                        Log.e(TAG, "Error loading stock", e);
                        Toast.makeText(this, "Error loading blood stock: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                        return;
                    }

                    if (querySnapshot != null) {
                        // Reset all states first
                        for (int i = 0; i < outStockState.length; i++) {
                            outStockState[i] = false;
                        }

                        // Update with latest data
                        for (DocumentSnapshot doc : querySnapshot.getDocuments()) {
                            String bloodType = doc.getString("bloodType");
                            Boolean outStock = doc.getBoolean("outStock");

                            if (bloodType == null || outStock == null) continue;

                            for (int i = 0; i < BLOOD_TYPES.length; i++) {
                                if (BLOOD_TYPES[i].equals(bloodType)) {
                                    outStockState[i] = outStock;
                                    updateUI(i);
                                    break;
                                }
                            }
                        }
                    }
                });
    }

    /**
     * Toggle state dan hantar ke API
     */
    private void toggleStock(int idx) {
        outStockState[idx] = !outStockState[idx];
        updateUI(idx);
        saveToApi(idx);
    }

    /**
     * Update UI ikut state semasa
     */
    private void updateUI(int idx) {
        boolean isOutStock = outStockState[idx];

        if (isOutStock) {
            // Insufficient — merah
            tvStatus[idx].setText("Insufficient");
            tvStatus[idx].setTextColor(Color.parseColor("#C62828"));
            btnToggle[idx].setText("Set Sufficient");
            btnToggle[idx].setBackgroundTintList(
                    android.content.res.ColorStateList.valueOf(Color.parseColor("#C62828"))
            );
        } else {
            // Sufficient — hijau
            tvStatus[idx].setText("Sufficient");
            tvStatus[idx].setTextColor(Color.parseColor("#2E7D32"));
            btnToggle[idx].setText("Set Insufficient");
            btnToggle[idx].setBackgroundTintList(
                    android.content.res.ColorStateList.valueOf(Color.parseColor("#2E7D32"))
            );
        }
    }

    /**
     * Save the new state through the API (PUT staff/stock).
     * The server finds the staff's centre from the token, so no centreID is sent.
     */
    private void saveToApi(int idx) {
        String bloodType = BLOOD_TYPES[idx];
        boolean insufficient = outStockState[idx];

        // Loading state: the first call after idle can take up to 60 s
        btnToggle[idx].setEnabled(false);
        btnToggle[idx].setText("Saving...");

        ApiClient.get().updateStock(new StockRequest(bloodType, insufficient))
                .enqueue(new Callback<StockResponse>() {
                    @Override
                    public void onResponse(@NonNull Call<StockResponse> call,
                                           @NonNull Response<StockResponse> response) {
                        if (isFinishing() || isDestroyed()) return;
                        btnToggle[idx].setEnabled(true);

                        StockResponse body = response.body();
                        if (!response.isSuccessful() || body == null) {
                            rollback(idx);
                            showError(ApiError.from(response), response.code());
                            return;
                        }

                        updateUI(idx);
                        String msg = body.insufficient ? "Insufficient" : "Sufficient";
                        if (body.insufficient && !body.pushed) {
                            // Not an error: the stock was saved, only the push alert failed
                            msg += " (saved, but the alert was not sent)";
                        }
                        Toast.makeText(StockActivity.this, bloodType + " → " + msg, Toast.LENGTH_SHORT).show();
                        Log.d(TAG, "Saved via API: " + bloodType + " insufficient=" + body.insufficient
                                + " pushed=" + body.pushed);
                    }

                    @Override
                    public void onFailure(@NonNull Call<StockResponse> call, @NonNull Throwable t) {
                        if (isFinishing() || isDestroyed()) return;
                        Log.w(TAG, "staff/stock unreachable", t);
                        btnToggle[idx].setEnabled(true);
                        rollback(idx);
                        Toast.makeText(StockActivity.this,
                                "Cannot reach the server. The first request can take up to a minute. Please try again.",
                                Toast.LENGTH_LONG).show();
                    }
                });
    }

    /** Puts the button back to how it was if the save failed. */
    private void rollback(int idx) {
        outStockState[idx] = !outStockState[idx];
        updateUI(idx);
    }

    private void showError(ApiError err, int httpCode) {
        String code = (err != null) ? err.error : null;
        String msg;
        if ("NO_CENTRE".equals(code)) {
            msg = "Your staff account has no centre assigned. Please contact the admin.";
        } else if ("BAD_REQUEST".equals(code)) {
            msg = "App error: a wrong blood type value was sent.";
        } else if (err != null && err.message != null) {
            msg = err.message;
        } else {
            msg = "Could not update the stock (HTTP " + httpCode + ").";
        }

        new AlertDialog.Builder(this)
                .setTitle("Update failed")
                .setMessage(msg)
                .setPositiveButton("OK", null)
                .show();
    }

    /**
     * ⚠️ TEMPORARY CLEANUP — run once to fix docs created with a trailing-space centreID.
     * Finds bloodStock docs where centreID has leading/trailing whitespace, recreates
     * a clean doc under the trimmed centreID (set to sufficient), and deletes the bad one.
     * REMOVE the call to this in onCreate() after running it once successfully.
     */
    private void cleanupBadBloodStockDocs() {
        db.collection("bloodStock").get()
                .addOnSuccessListener(querySnapshot -> {
                    int fixedCount = 0;
                    for (DocumentSnapshot doc : querySnapshot.getDocuments()) {
                        String centreID = doc.getString("centreID");
                        String bloodType = doc.getString("bloodType");
                        if (centreID == null || bloodType == null) continue;

                        String trimmedCentreID = centreID.trim();

                        if (!centreID.equals(trimmedCentreID)) {
                            Log.d(TAG, "Fixing bad doc: " + doc.getId());

                            String correctDocId = trimmedCentreID + "_" +
                                    bloodType.replace("+", "Plus").replace("-", "Minus");

                            Map<String, Object> fixedData = new HashMap<>();
                            fixedData.put("centreID", trimmedCentreID);
                            fixedData.put("bloodType", bloodType);
                            fixedData.put("outStock", false);
                            fixedData.put("lastUpdated", Timestamp.now());

                            db.collection("bloodStock").document(correctDocId).set(fixedData);
                            db.collection("bloodStock").document(doc.getId()).delete();
                            fixedCount++;
                        }
                    }
                    Log.d(TAG, "Cleanup done. Fixed " + fixedCount + " doc(s).");
                    if (fixedCount > 0) {
                        Toast.makeText(this, "Cleanup: fixed " + fixedCount + " doc(s)", Toast.LENGTH_SHORT).show();
                    }
                })
                .addOnFailureListener(e -> Log.e(TAG, "Cleanup failed: " + e.getMessage()));
    }

    private void setupBottomNav() {
        BottomNavigationView bottomNav = findViewById(R.id.bottomNavigation);
        bottomNav.setSelectedItemId(R.id.nav_stock);
        bottomNav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_dashboard) {
                startActivity(new Intent(this, StaffDashboardActivity.class));
                finish(); overridePendingTransition(0, 0); return true;
            } else if (id == R.id.nav_queue) {
                startActivity(new Intent(this, QueueActivity.class));
                finish(); overridePendingTransition(0, 0); return true;
            } else if (id == R.id.nav_search) {
                startActivity(new Intent(this, SearchActivity.class));
                finish(); overridePendingTransition(0, 0); return true;
            } else if (id == R.id.nav_stock) {
                overridePendingTransition(0, 0); return true;
            } else if (id == R.id.nav_profile) {
                startActivity(new Intent(this, StaffProfileActivity.class));
                finish(); overridePendingTransition(0, 0); return true;
            }
            return false;
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (stockListener != null) {
            stockListener.remove();
        }
    }
}