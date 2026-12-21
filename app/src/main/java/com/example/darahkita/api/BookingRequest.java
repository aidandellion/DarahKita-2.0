package com.example.darahkita.api;

import java.util.Map;

/** Body of POST bookings: {"centreId": "C001", "bookingDate": "2026-12-05", "timeslot": "10:00 AM", "answers": {...}} */
public class BookingRequest {
    public String centreId;
    public String bookingDate; // yyyy-MM-dd
    public String timeslot;    // exactly the slot text, e.g. "09:00 AM"
    public Map<String, Boolean> answers;

    public BookingRequest(String centreId, String bookingDate, String timeslot, Map<String, Boolean> answers) {
        this.centreId = centreId;
        this.bookingDate = bookingDate;
        this.timeslot = timeslot;
        this.answers = answers;
    }
}
