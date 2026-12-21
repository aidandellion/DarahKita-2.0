package com.example.darahkita.activities.donor;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.example.darahkita.R;
import com.example.darahkita.adapters.HistoryAdapter;
import com.example.darahkita.api.ApiClient;
import com.example.darahkita.api.MyEligibilityResponse;
import com.example.darahkita.models.Booking;
import com.example.darahkita.utils.BottomNavHelper;
import com.google.firebase.auth.FirebaseAuth;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class DonationHistoryActivity extends AppCompatActivity {
    private RecyclerView rvHistory;
    private TextView tvNextEligibleDate;
    private List<Booking> historyList = new ArrayList<>();
    private String nextEligibleDateIso;
    private HistoryAdapter adapter;
    private static final String TAG = "DonationHistory";
    private Call<MyEligibilityResponse> eligibilityCall;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_donation_history);
        rvHistory = findViewById(R.id.rvHistory);
        tvNextEligibleDate = findViewById(R.id.tvNextEligibleDate);
        rvHistory.setLayoutManager(new LinearLayoutManager(this));
        adapter = new HistoryAdapter(historyList);
        rvHistory.setAdapter(adapter);

        findViewById(R.id.btnViewCalendar).setOnClickListener(v -> {
            Intent intent = new Intent(this, DonationScheduleActivity.class);
            intent.putExtra("nextEligibleDateIso", nextEligibleDateIso);
            startActivity(intent);
        });

        loadHistory();
        loadNextEligibleDate();
        BottomNavHelper.setup(this, BottomNavHelper.TAB_HISTORY);
    }

    private void loadHistory() {
        if (FirebaseAuth.getInstance().getCurrentUser() == null) return;
        String uid = FirebaseAuth.getInstance().getCurrentUser().getUid();

        FirebaseFirestore.getInstance().collection("donation")   // aiman punye - history baca donation skang jgn kacau
                .whereEqualTo("userID", uid)
                .get()
                .addOnSuccessListener(querySnapshot -> {
                    historyList.clear();
                    for (QueryDocumentSnapshot doc : querySnapshot) {
                        Booking booking = doc.toObject(Booking.class);
                        if (booking == null || booking.getBookingDate() == null) continue;
                        historyList.add(booking);
                    }
                    historyList.sort((a, b) -> b.getBookingDate().compareTo(a.getBookingDate()));
                    adapter.notifyDataSetChanged();
                })
                .addOnFailureListener(e -> { /* aiman punye - firestore fetch failed */ });
    }

    @Override
    protected void onDestroy() {
        if (eligibilityCall != null) eligibilityCall.cancel();
        super.onDestroy();
    }

    /** Next eligible date comes from the server now: GET me/eligibility (endpoint 2). */
    private void loadNextEligibleDate() {
        if (FirebaseAuth.getInstance().getCurrentUser() == null) return;
        tvNextEligibleDate.setText("Loading...");
        eligibilityCall = ApiClient.get().getMyEligibility();
        eligibilityCall.enqueue(new Callback<MyEligibilityResponse>() {
            @Override
            public void onResponse(@NonNull Call<MyEligibilityResponse> call, @NonNull Response<MyEligibilityResponse> response) {
                if (isFinishing() || isDestroyed()) return;
                MyEligibilityResponse body = response.body();
                if (!response.isSuccessful() || body == null) {
                    Log.w(TAG, "me/eligibility failed: HTTP " + response.code());
                    tvNextEligibleDate.setText("Couldn't load. Try again later.");
                    return;
                }
                nextEligibleDateIso = body.nextEligibleDate;
                if (body.eligibleNow) {
                    tvNextEligibleDate.setText("You're eligible now");
                } else {
                    tvNextEligibleDate.setText(formatDate(body.nextEligibleDate));
                }
            }

            @Override
            public void onFailure(@NonNull Call<MyEligibilityResponse> call, @NonNull Throwable t) {
                if (call.isCanceled() || isFinishing() || isDestroyed()) return;
                Log.w(TAG, "me/eligibility unreachable", t);
                tvNextEligibleDate.setText("Couldn't load. Try again later.");
            }
        });
    }

    /** "2027-01-15" -> "15 January 2027". Falls back to the raw string. */
    private String formatDate(String iso) {
        if (iso == null) return "";
        try {
            SimpleDateFormat in = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            SimpleDateFormat out = new SimpleDateFormat("d MMMM yyyy", Locale.US);
            return out.format(in.parse(iso));
        } catch (ParseException e) {
            return iso;
        }
    }
}
