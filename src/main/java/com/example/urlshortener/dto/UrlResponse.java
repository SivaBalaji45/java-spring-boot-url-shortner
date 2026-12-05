package com.example.urlshortener.dto;

import java.time.Instant;

/**
 * Public representation of a shortened URL and its summary metadata.
 */
public record UrlResponse(
        Long id,
        String shortCode,
        String shortUrl,
        String originalUrl,
        boolean customAlias,
        Instant createdAt,
        Instant expiresAt,
        Instant lastAccessedAt,
        long clickCount,
        boolean expired
) {
}
