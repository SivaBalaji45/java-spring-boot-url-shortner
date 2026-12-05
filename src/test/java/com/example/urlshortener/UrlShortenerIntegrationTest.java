package com.example.urlshortener;

import com.example.urlshortener.model.ShortUrl;
import com.example.urlshortener.repository.ClickEventRepository;
import com.example.urlshortener.repository.ShortUrlRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class UrlShortenerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ShortUrlRepository shortUrlRepository;

    @Autowired
    private ClickEventRepository clickEventRepository;

    @BeforeEach
    void cleanDatabase() {
        clickEventRepository.deleteAll();
        shortUrlRepository.deleteAll();
    }

    @Test
    void createRedirectStatsAndDeleteLifecycle() throws Exception {
        mockMvc.perform(post("/api/v1/urls")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "originalUrl": "https://spring.io/projects/spring-boot",
                                  "customAlias": "spring-boot",
                                  "ttlDays": 7
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.shortCode").value("spring-boot"))
                .andExpect(jsonPath("$.shortUrl").value("http://localhost:8080/spring-boot"))
                .andExpect(jsonPath("$.customAlias").value(true))
                .andExpect(jsonPath("$.clickCount").value(0));

        mockMvc.perform(get("/spring-boot")
                        .header("User-Agent", "JUnit-Client")
                        .header("Referer", "https://example.org"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "https://spring.io/projects/spring-boot"));

        mockMvc.perform(get("/api/v1/urls/spring-boot/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.url.clickCount").value(1))
                .andExpect(jsonPath("$.recentClicks", hasSize(1)))
                .andExpect(jsonPath("$.recentClicks[0].userAgent").value("JUnit-Client"));

        mockMvc.perform(delete("/api/v1/urls/spring-boot"))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/spring-boot"))
                .andExpect(status().isNotFound());
    }

    @Test
    void returnsConflictForDuplicateAlias() throws Exception {
        String payload = """
                {
                  "originalUrl": "https://example.com/a",
                  "customAlias": "my-link"
                }
                """;

        mockMvc.perform(post("/api/v1/urls").contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/urls").contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void returnsGoneForExpiredLink() throws Exception {
        ShortUrl expired = new ShortUrl(
                "expired1",
                "https://example.com/old",
                true,
                Instant.now().minus(1, ChronoUnit.HOURS)
        );
        shortUrlRepository.save(expired);

        mockMvc.perform(get("/expired1"))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.status").value(410));
    }

    @Test
    void returnsBadRequestForInvalidUrl() throws Exception {
        mockMvc.perform(post("/api/v1/urls")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "originalUrl": "not-a-valid-url",
                                  "customAlias": "a"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.customAlias").exists());
    }
}
