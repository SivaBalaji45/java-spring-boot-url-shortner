package com.example.urlshortener.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/**
 * Request payload for creating a shortened URL.
 */
public record CreateUrlRequest(
        @NotBlank(message = "originalUrl must not be blank")
        @Size(max = 2048, message = "originalUrl must not exceed 2048 characters")
        String originalUrl,

        @Size(min = 3, max = 32, message = "customAlias must be between 3 and 32 characters")
        @Pattern(
                regexp = "^[a-zA-Z0-9_-]+$",
                message = "customAlias may only contain letters, digits, hyphens, and underscores"
        )
        String customAlias,

        Instant expiresAt,

        @Min(value = 1, message = "ttlDays must be at least 1")
        @Max(value = 3650, message = "ttlDays must not exceed 3650")
        Integer ttlDays
) {
}
