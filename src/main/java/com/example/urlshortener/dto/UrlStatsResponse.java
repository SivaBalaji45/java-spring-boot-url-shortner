package com.example.urlshortener.dto;

import java.time.Instant;
import java.util.List;

/**
 * Detailed analytics response for a shortened URL, including recent redirect events.
 */
public record UrlStatsResponse(
        UrlResponse url,
        List<ClickEventSummary> recentClicks
) {
    public record ClickEventSummary(
            Instant clickedAt,
            String userAgent,
            String referer
    ) {
    }
}
