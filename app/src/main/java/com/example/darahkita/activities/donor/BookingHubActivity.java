package com.example.darahkita.activities.donor;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;

import com.example.darahkita.R;
import com.example.darahkita.api.ApiClient;
import com.example.darahkita.api.ApiError;
import com.example.darahkita.api.CheckInRequest;
import com.example.darahkita.api.CheckInResponse;
import com.example.darahkita.api.MyEligibilityResponse;
import com.example.darahkita.models.Booking;
import com.example.darahkita.models.Centre;
import com.example.darahkita.utils.BottomNavHelper;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Locale;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class BookingHubActivity extends AppCompatActivity {

    private static final String TAG = "BookingHub";
    private static final int CHECK_IN_LOCATION_REQUEST = 200;

    private FusedLocationProviderClient fusedLocationClient;
    private Booking currentUpcomingBooking;
    private Centre currentCentre;
    private String currentBookingKey;
    private LinearLayout cardCheckIn;
    private TextView tvCheckInStatus;

    private Location cachedLocation;

    private Call<MyEligibilityResponse> eligibilityCall;
    private Call<CheckInResponse> checkInCall;
    private AlertDialog loadingDialog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_booking_hub);

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);
        cardCheckIn = findViewById(R.id.cardCheckIn);
        tvCheckInStatus = findViewById(R.id.tvCheckInStatus);

        requestNotificationPermission();

        findViewById(R.id.cardBookSlot).setOnClickListener(v -> checkEligibilityAndProceed());
        cardCheckIn.setOnClickListener(v -> handleCheckIn());

        BottomNavHelper.setup(this, BottomNavHelper.TAB_BOOKING);
    }

    @Override
    protected void onDestroy() {
        if (eligibilityCall != null) eligibilityCall.cancel();
        if (checkInCall != null) checkInCall.cancel();
        hideLoading();
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        cachedLocation = null;
        loadUpcomingBookingThenCheckLocation();
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this,
                        new String[]{Manifest.permission.POST_NOTIFICATIONS}, 101);
            }
        }
    }

    private void loadUpcomingBookingThenCheckLocation() {
        if (FirebaseAuth.getInstance().getCurrentUser() == null) return;
        String uid = FirebaseAuth.getInstance().getCurrentUser().getUid();

        FirebaseFirestore.getInstance().collection("booking")
                .whereEqualTo("userID", uid)
                .get()
                .addOnSuccessListener(querySnapshot -> {
                    Booking earliest = null;
                    String earliestId = null;

                    for (QueryDocumentSnapshot doc : querySnapshot) {
                        Booking booking = doc.toObject(Booking.class);
                        if (booking == null || !isActive(booking.getStatus())) continue;

                        if (earliest == null || booking.getBookingDate().compareTo(earliest.getBookingDate()) < 0) {
                            earliest = booking;
                            earliestId = doc.getId();
                        }
                    }

                    currentUpcomingBooking = earliest;
                    currentBookingKey = earliestId;

                    if (currentUpcomingBooking != null) {
                        fetchCentreThenLocation();
                    } else {
                        setCardGrey();
                    }
                })
                .addOnFailureListener(e -> setCardGrey());
    }

    private void fetchCentreThenLocation() {
        FirebaseFirestore.getInstance().collection("centre")
                .document(currentUpcomingBooking.getCentreID())
                .get()
                .addOnSuccessListener(doc -> {
                    currentCentre = doc.toObject(Centre.class);
                    if (currentCentre != null) currentCentre.setCentreId(doc.getId());
                    updateCheckInCard();
                })
                .addOnFailureListener(e -> updateCheckInCard());
    }

    /** The server decides whether the donor is close enough (endpoint 5), so the card no longer measures distance. */
    private void updateCheckInCard() {
        if (currentUpcomingBooking == null) {
            setCardGrey();
        } else if (currentUpcomingBooking.isCheckedIn()) {
            cardCheckIn.setBackgroundResource(R.drawable.bg_card_dark);
            tvCheckInStatus.setText("You're checked in. Please wait for the staff.");
            tvCheckInStatus.setVisibility(View.VISIBLE);
        } else {
            cardCheckIn.setBackgroundResource(R.drawable.bg_card_green);
            tvCheckInStatus.setText("Arrived at the centre? Tap to check in.");
            tvCheckInStatus.setVisibility(View.VISIBLE);
        }
    }

    private void setCardGrey() {
        cardCheckIn.setBackgroundResource(R.drawable.bg_card_dark);
        tvCheckInStatus.setVisibility(View.GONE);
    }

    private void handleCheckIn() {
        if (currentUpcomingBooking == null || currentBookingKey == null) {
            new AlertDialog.Builder(this)
                    .setTitle("No Upcoming Booking")
                    .setMessage("You don't have any upcoming appointments to check in to.")
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }

        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.ACCESS_FINE_LOCATION},
                    CHECK_IN_LOCATION_REQUEST);
            return;
        }

        performLocationCheckIn();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode,
                                           @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == CHECK_IN_LOCATION_REQUEST) {
            if (grantResults.length > 0 &&
                    grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                performLocationCheckIn();
            } else {
                Toast.makeText(this, "Location permission needed for check-in",
                        Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void performLocationCheckIn() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) return;

        fusedLocationClient.getLastLocation().addOnSuccessListener(location -> {
            cachedLocation = location;
            if (location == null) {
                Toast.makeText(this, "Unable to get location. Try moving outdoors.",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            sendCheckIn(location);
        });
    }

    /** POST bookings/{id}/check-in (endpoint 5). The server measures the distance and saves checkedIn. */
    private void sendCheckIn(Location location) {
        if (checkInCall != null) checkInCall.cancel();
        showLoading("Checking you in...");
        checkInCall = ApiClient.get().checkIn(currentBookingKey,
                new CheckInRequest(location.getLatitude(), location.getLongitude()));
        checkInCall.enqueue(new Callback<CheckInResponse>() {
            @Override
            public void onResponse(@NonNull Call<CheckInResponse> call, @NonNull Response<CheckInResponse> response) {
                if (isFinishing() || isDestroyed()) return;
                hideLoading();
                if (response.isSuccessful() && response.body() != null) {
                    currentUpcomingBooking.setCheckedIn(true);
                    updateCheckInCard();
                    new AlertDialog.Builder(BookingHubActivity.this)
                            .setTitle("Checked In!")
                            .setMessage("You have successfully checked in at "
                                    + centreName()
                                    + ". Thank you for donating!")
                            .setCancelable(false)
                            .setPositiveButton("OK", null)
                            .show();
                } else {
                    showCheckInError(ApiError.from(response), response.code());
                }
            }

            @Override
            public void onFailure(@NonNull Call<CheckInResponse> call, @NonNull Throwable t) {
                if (call.isCanceled() || isFinishing() || isDestroyed()) return;
                Log.w(TAG, "check-in unreachable", t);
                hideLoading();
                showMessage("Can't reach the server", "Check your internet and try again. "
                        + "The first try can take up to a minute while the server wakes up.");
            }
        });
    }

    private void showCheckInError(ApiError err, int httpCode) {
        String code = err != null && err.error != null ? err.error : "";
        switch (code) {
            case "NOT_AT_CENTRE":
                String away = (err.distanceMetres != null)
                        ? " You are about " + Math.round(err.distanceMetres) + " m away."
                        : "";
                showMessage("Not at Centre", "You don't seem to be at " + centreName()
                        + " yet." + away + " Please arrive at the centre to check in.");
                break;
            case "ALREADY_CHECKED_IN":
                currentUpcomingBooking.setCheckedIn(true);
                updateCheckInCard();
                showMessage("Already Checked In", "You're already checked in for this booking.");
                break;
            case "BAD_STATUS":
                showMessage("Booking Closed", "This booking is no longer active.");
                loadUpcomingBookingThenCheckLocation();
                break;
            case "BOOKING_NOT_FOUND":
                showMessage("Booking Not Found", "We couldn't find this booking. Please refresh.");
                loadUpcomingBookingThenCheckLocation();
                break;
            case "BAD_COORDS":
                showMessage("Location Problem", "We couldn't read your location. Please try again.");
                break;
            default:
                showMessage("Check-in Failed", "Something went wrong (HTTP " + httpCode + "). Please try again.");
        }
    }

    private String centreName() {
        return (currentCentre != null && currentCentre.getName() != null) ? currentCentre.getName() : "the centre";
    }

    private void showMessage(String title, String message) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("OK", null)
                .show();
    }

    private void checkEligibilityAndProceed() {
        if (FirebaseAuth.getInstance().getCurrentUser() == null) {
            startActivity(new Intent(this, EligibilityScreeningActivity.class));
            return;
        }

        // Reading the donor's own bookings is still allowed. Active = Upcoming / Pending / Eligible (API.md "Data rules").
        String uid = FirebaseAuth.getInstance().getCurrentUser().getUid();
        FirebaseFirestore.getInstance().collection("booking")
                .whereEqualTo("userID", uid)
                .get()
                .addOnSuccessListener(querySnapshot -> {
                    for (QueryDocumentSnapshot doc : querySnapshot) {
                        Booking booking = doc.toObject(Booking.class);
                        if (booking != null && isActive(booking.getStatus())) {
                            showAlreadyHasUpcomingDialog();
                            return;
                        }
                    }
                    fetchEligibilityFromApi();
                })
                .addOnFailureListener(e -> fetchEligibilityFromApi());
    }

    private boolean isActive(String status) {
        return "Upcoming".equals(status) || "Pending".equals(status) || "Eligible".equals(status);
    }

    /** The 56-day rule now lives on the server: GET me/eligibility (endpoint 2). */
    private void fetchEligibilityFromApi() {
        if (eligibilityCall != null) eligibilityCall.cancel();
        showLoading("Checking eligibility...");
        eligibilityCall = ApiClient.get().getMyEligibility();
        eligibilityCall.enqueue(new Callback<MyEligibilityResponse>() {
            @Override
            public void onResponse(@NonNull Call<MyEligibilityResponse> call, @NonNull Response<MyEligibilityResponse> response) {
                if (isFinishing() || isDestroyed()) return;
                hideLoading();
                MyEligibilityResponse body = response.body();
                if (!response.isSuccessful() || body == null) {
                    // The screening (endpoint 3) and booking (endpoint 4) check the 56-day rule again on the server,
                    // so letting the donor continue here is safe.
                    Log.w(TAG, "me/eligibility failed: HTTP " + response.code());
                    proceedToScreening();
                    return;
                }
                if (body.eligibleNow) {
                    proceedToScreening();
                } else {
                    showNotEligibleYetDialog(formatDate(body.nextEligibleDate));
                }
            }

            @Override
            public void onFailure(@NonNull Call<MyEligibilityResponse> call, @NonNull Throwable t) {
                if (call.isCanceled() || isFinishing() || isDestroyed()) return;
                Log.w(TAG, "me/eligibility unreachable", t);
                hideLoading();
                proceedToScreening();
            }
        });
    }

    private void showLoading(String title) {
        hideLoading();
        loadingDialog = new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage("This can take up to a minute the first time.")
                .setCancelable(false)
                .create();
        loadingDialog.show();
    }

    private void hideLoading() {
        if (loadingDialog != null && loadingDialog.isShowing()) loadingDialog.dismiss();
    }

    /** "2027-01-15" -> "15 January 2027". Falls back to the raw string. */
    private String formatDate(String iso) {
        if (iso == null) return "a later date";
        try {
            SimpleDateFormat in = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            SimpleDateFormat out = new SimpleDateFormat("d MMMM yyyy", Locale.US);
            return out.format(in.parse(iso));
        } catch (ParseException e) {
            return iso;
        }
    }

    private void showNotEligibleYetDialog(String nextEligibleDate) {
        new AlertDialog.Builder(this)
                .setTitle("Not Eligible Yet")
                .setMessage("Based on your last completed donation, your body needs until "
                        + nextEligibleDate
                        + " to fully recover (56-day minimum). This is for your health and safety.")
                .setCancelable(false)
                .setPositiveButton("OK", null)
                .show();
    }

    private void showAlreadyHasUpcomingDialog() {
        new AlertDialog.Builder(this)
                .setTitle("You Already Have an Upcoming Appointment")
                .setMessage("Check your Dashboard or History to view it. If you need to change your appointment, please contact the centre directly.")
                .setCancelable(false)
                .setPositiveButton("OK", null)
                .show();
    }

    private void proceedToScreening() {
        startActivity(new Intent(this, EligibilityScreeningActivity.class));
    }
}