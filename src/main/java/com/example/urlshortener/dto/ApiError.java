package com.example.urlshortener.dto;

import java.time.Instant;
import java.util.Map;

/**
 * Standardized JSON error payload returned by the REST API.
 */
public record ApiError(
        Instant timestamp,
        int status,
        String error,
        String message,
        String path,
        Map<String, String> fieldErrors
) {
    public ApiError(Instant timestamp, int status, String error, String message, String path) {
        this(timestamp, status, error, message, path, Map.of());
    }
}
