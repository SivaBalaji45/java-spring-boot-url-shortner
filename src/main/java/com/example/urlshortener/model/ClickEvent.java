package com.example.urlshortener.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Audit record capturing an individual redirect hit on a short URL.
 */
@Entity
@Table(
        name = "click_events",
        indexes = {
                @Index(name = "idx_click_events_short_url_id", columnList = "short_url_id"),
                @Index(name = "idx_click_events_clicked_at", columnList = "clicked_at")
        }
)
public class ClickEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "short_url_id", nullable = false)
    private ShortUrl shortUrl;

    @Column(name = "clicked_at", nullable = false, updatable = false)
    private Instant clickedAt;

    @Column(name = "user_agent", length = 512)
    private String userAgent;

    @Column(name = "referer", length = 512)
    private String referer;

    protected ClickEvent() {
    }

    public ClickEvent(ShortUrl shortUrl, Instant clickedAt, String userAgent, String referer) {
        this.shortUrl = shortUrl;
        this.clickedAt = clickedAt;
        this.userAgent = userAgent;
        this.referer = referer;
    }

    @PrePersist
    void onCreate() {
        if (this.clickedAt == null) {
            this.clickedAt = Instant.now();
        }
    }

    public Long getId() {
        return id;
    }

    public ShortUrl getShortUrl() {
        return shortUrl;
    }

    public Instant getClickedAt() {
        return clickedAt;
    }

    public String getUserAgent() {
        return userAgent;
    }

    public String getReferer() {
        return referer;
    }
}
