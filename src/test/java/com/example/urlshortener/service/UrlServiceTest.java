package com.example.urlshortener.service;

import com.example.urlshortener.config.AppProperties;
import com.example.urlshortener.dto.CreateUrlRequest;
import com.example.urlshortener.dto.UrlResponse;
import com.example.urlshortener.exception.AliasAlreadyExistsException;
import com.example.urlshortener.exception.InvalidUrlRequestException;
import com.example.urlshortener.model.ShortUrl;
import com.example.urlshortener.repository.ClickEventRepository;
import com.example.urlshortener.repository.ShortUrlRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UrlServiceTest {

    @Mock
    private ShortUrlRepository shortUrlRepository;

    @Mock
    private ClickEventRepository clickEventRepository;

    @Mock
    private ShortCodeGenerator shortCodeGenerator;

    private UrlService urlService;

    @BeforeEach
    void setUp() {
        AppProperties properties = new AppProperties();
        properties.setBaseUrl("https://sho.rt");
        urlService = new UrlService(shortUrlRepository, clickEventRepository, shortCodeGenerator, properties);
    }

    @Test
    void createsGeneratedShortUrlWhenNoAliasProvided() {
        when(shortCodeGenerator.generate(7)).thenReturn("Ab3Xy9Z");
        when(shortUrlRepository.existsByShortCode("Ab3Xy9Z")).thenReturn(false);
        when(shortUrlRepository.saveAndFlush(any(ShortUrl.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        UrlResponse response = urlService.createShortUrl(
                new CreateUrlRequest("https://example.com/docs", null, null, 10)
        );

        assertThat(response.shortCode()).isEqualTo("Ab3Xy9Z");
        assertThat(response.shortUrl()).isEqualTo("https://sho.rt/Ab3Xy9Z");
        assertThat(response.customAlias()).isFalse();
        assertThat(response.expiresAt()).isAfter(Instant.now().plus(9, ChronoUnit.DAYS));
    }

    @Test
    void rejectsDuplicateCustomAlias() {
        when(shortUrlRepository.existsByShortCode("docs")).thenReturn(true);

        assertThatThrownBy(() -> urlService.createShortUrl(
                new CreateUrlRequest("https://example.com", "docs", null, null)
        )).isInstanceOf(AliasAlreadyExistsException.class);
    }

    @Test
    void rejectsReservedAlias() {
        assertThatThrownBy(() -> urlService.createShortUrl(
                new CreateUrlRequest("https://example.com", "api", null, null)
        )).isInstanceOf(InvalidUrlRequestException.class);
    }

    @Test
    void rejectsUnsupportedScheme() {
        assertThatThrownBy(() -> urlService.createShortUrl(
                new CreateUrlRequest("ftp://example.com/file", null, null, null)
        )).isInstanceOf(InvalidUrlRequestException.class);
    }

    @Test
    void rejectsBothExpiresAtAndTtlDays() {
        assertThatThrownBy(() -> urlService.createShortUrl(
                new CreateUrlRequest("https://example.com", null, Instant.now().plusSeconds(3600), 5)
        )).isInstanceOf(InvalidUrlRequestException.class);
    }
}
