package com.example.darahkita.api;

import com.google.gson.Gson;

import java.util.List;

import retrofit2.Response;

/** Error body from the API: { "error": "SLOT_FULL", "message": "...", "reasons": [...] } */
public class ApiError {
    public String error;
    public String message;
    public List<String> reasons;

    /** Reads the error body of a failed response. Returns null if it can't be read. */
    public static ApiError from(Response<?> response) {
        try {
            if (response.errorBody() == null) return null;
            return new Gson().fromJson(response.errorBody().charStream(), ApiError.class);
        } catch (Exception e) {
            return null;
        }
    }
}