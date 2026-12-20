package com.example.darahkita.api;

/** Body for PATCH staff/bookings/{id}/status. See api/docs/API.md endpoint 6. */
public class StatusRequest {
    public final String status;

    public StatusRequest(String status) {
        this.status = status;
    }
}