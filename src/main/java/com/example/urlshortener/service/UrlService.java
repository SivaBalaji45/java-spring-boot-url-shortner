package com.example.urlshortener.service;

import com.example.urlshortener.config.AppProperties;
import com.example.urlshortener.dto.CreateUrlRequest;
import com.example.urlshortener.dto.UrlResponse;
import com.example.urlshortener.dto.UrlStatsResponse;
import com.example.urlshortener.exception.AliasAlreadyExistsException;
import com.example.urlshortener.exception.InvalidUrlRequestException;
import com.example.urlshortener.exception.ShortUrlExpiredException;
import com.example.urlshortener.exception.ShortUrlNotFoundException;
import com.example.urlshortener.model.ClickEvent;
import com.example.urlshortener.model.ShortUrl;
import com.example.urlshortener.repository.ClickEventRepository;
import com.example.urlshortener.repository.ShortUrlRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Core business logic for creating, resolving, inspecting, and deleting shortened URLs.
 */
@Service
public class UrlService {

    private static final Set<String> RESERVED_CODES = Set.of(
            "api", "actuator", "h2-console", "health", "swagger-ui", "v3"
    );
    private static final int MAX_HEADER_LENGTH = 512;

    private final ShortUrlRepository shortUrlRepository;
    private final ClickEventRepository clickEventRepository;
    private final ShortCodeGenerator shortCodeGenerator;
    private final AppProperties appProperties;

    public UrlService(
            ShortUrlRepository shortUrlRepository,
            ClickEventRepository clickEventRepository,
            ShortCodeGenerator shortCodeGenerator,
            AppProperties appProperties
    ) {
        this.shortUrlRepository = shortUrlRepository;
        this.clickEventRepository = clickEventRepository;
        this.shortCodeGenerator = shortCodeGenerator;
        this.appProperties = appProperties;
    }

    /**
     * Validates the target URL and optional alias/expiration, persists the mapping, and returns metadata.
     */
    @Transactional
    public UrlResponse createShortUrl(CreateUrlRequest request) {
        String normalizedUrl = validateAndNormalizeUrl(request.originalUrl());
        Instant now = Instant.now();
        Instant expiresAt = resolveExpiresAt(request, now);

        String alias = request.customAlias() != null ? request.customAlias().trim() : null;
        if (alias != null && !alias.isEmpty()) {
            validateAlias(alias);
            if (shortUrlRepository.existsByShortCode(alias)) {
                throw new AliasAlreadyExistsException(alias);
            }
            ShortUrl saved = saveWithConflictTranslation(new ShortUrl(alias, normalizedUrl, true, expiresAt), alias);
            return toResponse(saved, now);
        }

        int maxRetries = Math.max(1, appProperties.getShortCode().getMaxRetries());
        int codeLength = Math.max(4, appProperties.getShortCode().getLength());

        for (int attempt = 0; attempt < maxRetries; attempt++) {
            String candidate = shortCodeGenerator.generate(codeLength);
            if (RESERVED_CODES.contains(candidate.toLowerCase(Locale.ROOT))
                    || shortUrlRepository.existsByShortCode(candidate)) {
                continue;
            }
            try {
                ShortUrl saved = shortUrlRepository.saveAndFlush(new ShortUrl(candidate, normalizedUrl, false, expiresAt));
                return toResponse(saved, now);
            } catch (DataIntegrityViolationException ignored) {
                // Retry on rare concurrent hash collision.
            }
        }

        throw new IllegalStateException("Unable to generate a unique short code after " + maxRetries + " attempts");
    }

    /**
     * Resolves a short code for HTTP redirection, enforcing expiration and recording analytics.
     */
    @Transactional
    public String resolveAndRecordClick(String shortCode, String userAgent, String referer) {
        ShortUrl shortUrl = shortUrlRepository.findByShortCode(shortCode)
                .orElseThrow(() -> new ShortUrlNotFoundException(shortCode));

        Instant now = Instant.now();
        if (shortUrl.isExpired(now)) {
            throw new ShortUrlExpiredException(shortCode);
        }

        String targetUrl = shortUrl.getOriginalUrl();
        shortUrlRepository.incrementClickCount(shortUrl.getId(), now);
        clickEventRepository.save(new ClickEvent(
                shortUrlRepository.getReferenceById(shortUrl.getId()),
                now,
                truncateHeader(userAgent),
                truncateHeader(referer)
        ));

        return targetUrl;
    }

    /**
     * Returns summary metadata for a single shortened URL.
     */
    @Transactional(readOnly = true)
    public UrlResponse getUrlDetails(String shortCode) {
        ShortUrl shortUrl = findOrThrow(shortCode);
        return toResponse(shortUrl, Instant.now());
    }

    /**
     * Returns detailed analytics including the most recent click events for a shortened URL.
     */
    @Transactional(readOnly = true)
    public UrlStatsResponse getUrlStats(String shortCode) {
        ShortUrl shortUrl = findOrThrow(shortCode);
        List<UrlStatsResponse.ClickEventSummary> recentClicks = clickEventRepository
                .findTop10ByShortUrlOrderByClickedAtDesc(shortUrl)
                .stream()
                .map(event -> new UrlStatsResponse.ClickEventSummary(
                        event.getClickedAt(),
                        event.getUserAgent(),
                        event.getReferer()
                ))
                .toList();

        return new UrlStatsResponse(toResponse(shortUrl, Instant.now()), recentClicks);
    }

    /**
     * Returns a paginated list of all shortened URLs.
     */
    @Transactional(readOnly = true)
    public Page<UrlResponse> listUrls(Pageable pageable) {
        Instant now = Instant.now();
        return shortUrlRepository.findAll(pageable).map(entity -> toResponse(entity, now));
    }

    /**
     * Deletes a shortened URL and its recorded click events.
     */
    @Transactional
    public void deleteUrl(String shortCode) {
        ShortUrl shortUrl = findOrThrow(shortCode);
        clickEventRepository.deleteByShortUrl(shortUrl);
        shortUrlRepository.delete(shortUrl);
    }

    private ShortUrl findOrThrow(String shortCode) {
        return shortUrlRepository.findByShortCode(shortCode)
                .orElseThrow(() -> new ShortUrlNotFoundException(shortCode));
    }

    private ShortUrl saveWithConflictTranslation(ShortUrl entity, String alias) {
        try {
            return shortUrlRepository.saveAndFlush(entity);
        } catch (DataIntegrityViolationException ex) {
            throw new AliasAlreadyExistsException(alias);
        }
    }

    private String validateAndNormalizeUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new InvalidUrlRequestException("originalUrl must not be blank");
        }
        String trimmed = rawUrl.trim();
        URI uri;
        try {
            uri = URI.create(trimmed);
        } catch (IllegalArgumentException ex) {
            throw new InvalidUrlRequestException("Invalid URL syntax");
        }

        String scheme = uri.getScheme();
        if (scheme == null || (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https"))) {
            throw new InvalidUrlRequestException("URL scheme must be http or https");
        }
        if (uri.getHost() == null || uri.getHost().isBlank()) {
            throw new InvalidUrlRequestException("URL must include a valid host");
        }
        return trimmed;
    }

    private void validateAlias(String alias) {
        if (RESERVED_CODES.contains(alias.toLowerCase(Locale.ROOT))) {
            throw new InvalidUrlRequestException("customAlias '" + alias + "' is reserved");
        }
    }

    private Instant resolveExpiresAt(CreateUrlRequest request, Instant now) {
        if (request.expiresAt() != null && request.ttlDays() != null) {
            throw new InvalidUrlRequestException("Specify either expiresAt or ttlDays, not both");
        }
        if (request.expiresAt() != null) {
            if (!request.expiresAt().isAfter(now)) {
                throw new InvalidUrlRequestException("expiresAt must be in the future");
            }
            return request.expiresAt();
        }
        if (request.ttlDays() != null) {
            return now.plus(request.ttlDays(), ChronoUnit.DAYS);
        }
        return null;
    }

    private UrlResponse toResponse(ShortUrl entity, Instant now) {
        String base = appProperties.getBaseUrl().replaceAll("/+$", "");
        String fullShortUrl = base + "/" + entity.getShortCode();
        return new UrlResponse(
                entity.getId(),
                entity.getShortCode(),
                fullShortUrl,
                entity.getOriginalUrl(),
                entity.isCustomAlias(),
                entity.getCreatedAt(),
                entity.getExpiresAt(),
                entity.getLastAccessedAt(),
                entity.getClickCount(),
                entity.isExpired(now)
        );
    }

    private String truncateHeader(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.length() <= MAX_HEADER_LENGTH ? value : value.substring(0, MAX_HEADER_LENGTH);
    }
}
