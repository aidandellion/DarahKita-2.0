package com.example.darahkita.api;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.PATCH;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.Path;

/** DarahKita REST API endpoints (relative to ApiClient.BASE_URL). See api/docs/API.md. */
public interface DarahKitaApi {

    /** Donor: next eligible date and whether they can donate now (endpoint 2). */
    @GET("me/eligibility")
    Call<MyEligibilityResponse> getMyEligibility();

    /** Donor: GPS check-in, the server checks the distance to the centre (endpoint 5). */
    @POST("bookings/{id}/check-in")
    Call<CheckInResponse> checkIn(@Path("id") String bookingId, @Body CheckInRequest body);

    /** Questionnaire + 56-day rule. 200 with eligible/reasons/nextEligibleDate. */
    @POST("eligibility/check")
    Call<EligibilityResponse> checkEligibility(@Body EligibilityRequest request);

    /** Staff: mark Eligible, or close as Completed / Ineligible / Absent (endpoint 6). */
    @PATCH("staff/bookings/{id}/status")
    Call<StatusResponse> updateStatus(@Path("id") String bookingId, @Body StatusRequest body);

    /** Staff: mark a blood type sufficient or insufficient at the staff's centre (endpoint 7). */
    @PUT("staff/stock")
    Call<StockResponse> updateStock(@Body StockRequest body);

    /** Donor: validate and create a booking (endpoint 4). 201 with bookingId. */
    @POST("bookings")
    Call<BookingResponse> createBooking(@Body BookingRequest body);
}
