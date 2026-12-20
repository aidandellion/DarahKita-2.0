package com.example.darahkita.api;

/** 200 response of PATCH staff/bookings/{id}/status. */
public class StatusResponse {
    public String bookingId;
    public String donationId;
    public String status;
    public String nextEligibleDate;
}