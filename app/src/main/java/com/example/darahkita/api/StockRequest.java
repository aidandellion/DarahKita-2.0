package com.example.darahkita.api;

/** Body for PUT staff/stock. See api/docs/API.md endpoint 7. */
public class StockRequest {
    public final String bloodType;
    public final boolean insufficient;

    public StockRequest(String bloodType, boolean insufficient) {
        this.bloodType = bloodType;
        this.insufficient = insufficient;
    }
}