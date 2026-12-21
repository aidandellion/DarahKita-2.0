package com.example.darahkita.api;

/** Response of GET me/eligibility. nextEligibleDate is "YYYY-MM-DD", or null if the donor has never donated. */
public class MyEligibilityResponse {
    public String nextEligibleDate;
    public boolean eligibleNow;
}
