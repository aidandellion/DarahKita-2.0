package com.example.darahkita.api;

/** 200 response of PUT staff/stock. pushed=false only means the push alert failed. */
public class StockResponse {
    public String bloodType;
    public boolean insufficient;
    public boolean pushed;
}