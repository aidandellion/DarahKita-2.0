package com.example.darahkita.api;

/** Body of POST bookings/{id}/check-in: {"lat": 3.0739, "lng": 101.5184} */
public class CheckInRequest {
    public double lat;
    public double lng;

    public CheckInRequest(double lat, double lng) {
        this.lat = lat;
        this.lng = lng;
    }
}
