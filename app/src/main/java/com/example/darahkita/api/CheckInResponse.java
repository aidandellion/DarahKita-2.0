package com.example.darahkita.api;

/** 200 response of POST bookings/{id}/check-in: {"checkedIn": true, "status": "Upcoming", "distanceMetres": 14} */
public class CheckInResponse {
    public boolean checkedIn;
    public String status;
    public Double distanceMetres;
}
