# URL Shortener

A production-ready, RESTful URL shortener service built with **Java 25**, **Spring Boot 3.5**, **Spring Data JPA**, and **H2 / PostgreSQL**, featuring custom aliases, link expiration, click analytics, and a built-in web dashboard.

---

## Table of Contents

- [Features](#features)
- [Tech Stack](#tech-stack)
- [Architecture](#architecture)
- [Project Structure](#project-structure)
- [Getting Started](#getting-started)
  - [Prerequisites](#prerequisites)
  - [1. Run Locally with Maven (H2)](#1-run-locally-with-maven-h2)
  - [2. Run as a Packaged JAR](#2-run-as-a-packaged-jar)
  - [3. Run with Docker Compose (App + PostgreSQL)](#3-run-with-docker-compose-app--postgresql)
- [Configuration](#configuration)
- [API Reference](#api-reference)
  - [Create a Short URL](#create-a-short-url)
  - [Redirect to Original URL](#redirect-to-original-url)
  - [Get URL Metadata](#get-url-metadata)
  - [Get Click Analytics](#get-click-analytics)
  - [List Shortened URLs](#list-shortened-urls)
  - [Delete a Short URL](#delete-a-short-url)
  - [Error Responses](#error-responses)
- [Database Schema](#database-schema)
- [Web UI, Health & Console](#web-ui-health--console)
- [Testing](#testing)

---

## Features

- **Base62 Short Code Generation**: Generates URL-safe 7-character Base62 codes via `SecureRandom` with automatic database collision detection and retries.
- **Custom Aliases**: Supports user-defined aliases (`3–32` characters, `[a-zA-Z0-9_-]`) with reserved-path protection (`api`, `actuator`, `h2-console`, `health`, `swagger-ui`, `v3`) and conflict detection (`409 Conflict`).
- **Link Expiration**: Supports absolute ISO-8601 timestamps (`expiresAt`) or relative lifetimes (`ttlDays`, `1–3650` days). Expired links return `410 Gone`.
- **Click Analytics**: Atomically increments click counters, records `lastAccessedAt`, and logs individual redirect events (`clickedAt`, `User-Agent`, `Referer`).
- **URL Validation**: Enforces `http`/`https` schemes, valid hosts, and max length (`2048` characters), returning structured field-level validation errors.
- **Built-in Web Dashboard**: Single-page dashboard served at `/` for creating, copying, inspecting, and deleting links.
- **Zero-Setup Local & Containerized Postgres Modes**: Runs out of the box with in-memory H2, or switches cleanly to PostgreSQL via the `postgres` Spring profile and Docker Compose.

---

## Tech Stack

| Layer | Technology |
| --- | --- |
| Language | Java 25 |
| Framework | Spring Boot 3.5.16 (Web, Data JPA, Validation, Actuator) |
| Database | H2 (default local/test), PostgreSQL 16 (production/Docker) |
| Build Tool | Apache Maven |
| Containerization | Docker (multi-stage build), Docker Compose |
| Testing | JUnit 5, Mockito, Spring Boot MockMvc |

---

## Architecture

```mermaid
flowchart LR
    Client["Client / Browser"] -->|"POST/GET/DELETE /api/v1/urls"| UrlController
    Client -->|"GET /{shortCode}"| RedirectController
    UrlController --> UrlService
    RedirectController --> UrlService
    UrlService --> ShortCodeGenerator
    UrlService --> ShortUrlRepository
    UrlService --> ClickEventRepository
    ShortUrlRepository --> DB[("H2 / PostgreSQL")]
    ClickEventRepository --> DB
```

- **Controllers (`UrlController`, `RedirectController`)**: Handle HTTP serialization, pagination, Bean Validation, and `302 Found` redirects.
- **Service (`UrlService`)**: Normalizes and validates target URLs, checks reserved/duplicate aliases, resolves expirations, atomically increments click counts, and records click audit events.
- **Exception Handling (`GlobalExceptionHandler`)**: Translates domain and validation failures into uniform `ApiError` JSON payloads.

---

## Project Structure

```text
url-shortener/
├── Dockerfile
├── docker-compose.yml
├── pom.xml
├── README.md
└── src/
    ├── main/
    │   ├── java/com/example/urlshortener/
    │   │   ├── UrlShortenerApplication.java
    │   │   ├── config/
    │   │   │   └── AppProperties.java
    │   │   ├── controller/
    │   │   │   ├── RedirectController.java
    │   │   │   └── UrlController.java
    │   │   ├── dto/
    │   │   │   ├── ApiError.java
    │   │   │   ├── CreateUrlRequest.java
    │   │   │   ├── UrlResponse.java
    │   │   │   └── UrlStatsResponse.java
    │   │   ├── exception/
    │   │   │   ├── AliasAlreadyExistsException.java
    │   │   │   ├── GlobalExceptionHandler.java
    │   │   │   ├── InvalidUrlRequestException.java
    │   │   │   ├── ShortUrlExpiredException.java
    │   │   │   └── ShortUrlNotFoundException.java
    │   │   ├── model/
    │   │   │   ├── ClickEvent.java
    │   │   │   └── ShortUrl.java
    │   │   ├── repository/
    │   │   │   ├── ClickEventRepository.java
    │   │   │   └── ShortUrlRepository.java
    │   │   └── service/
    │   │       ├── ShortCodeGenerator.java
    │   │       └── UrlService.java
    │   └── resources/
    │       ├── application.yml
    │       ├── application-postgres.yml
    │       └── static/
    │           └── index.html
    └── test/
        └── java/com/example/urlshortener/
            ├── UrlShortenerIntegrationTest.java
            └── service/
                ├── ShortCodeGeneratorTest.java
                └── UrlServiceTest.java
```

---

## Getting Started

### Prerequisites

- **Local Maven run**: Java 25+ and Apache Maven 3.9+
- **Containerized run**: Docker and Docker Compose

### 1. Run Locally with Maven (H2)

```bash
git clone https://github.com/SivaBalaji45/java-spring-boot-url-shortner.git
cd java-spring-boot-url-shortner
mvn spring-boot:run
```

The server starts on `http://localhost:8080`.

### 2. Run as a Packaged JAR

```bash
mvn clean package
java -jar target/url-shortener-1.0.0.jar
```

> **macOS Homebrew JDK note:** If `java` reports `"Unable to locate a Java Runtime"`, run with `/opt/homebrew/opt/openjdk/bin/java -jar target/url-shortener-1.0.0.jar` or add `/opt/homebrew/opt/openjdk/bin` to your `PATH`.

### 3. Run with Docker Compose (App + PostgreSQL)

```bash
docker compose up --build
```

This builds the multi-stage container image, starts PostgreSQL 16 on port `5432`, waits for it to become healthy, and launches the Spring Boot app on port `8080` using the `postgres` profile.

To stop and clean up containers:

```bash
docker compose down
```

---

## Configuration

Default settings live in `src/main/resources/application.yml`, with PostgreSQL overrides in `src/main/resources/application-postgres.yml`.

| Property | Env Override | Default | Description |
| --- | --- | --- | --- |
| `server.port` | `SERVER_PORT` | `8080` | HTTP server port |
| `app.base-url` | `APP_BASE_URL` | `http://localhost:8080` | Base URL used to build `shortUrl` in API responses |
| `app.short-code.length` | `APP_SHORT_CODE_LENGTH` | `7` | Length of auto-generated Base62 short codes |
| `app.short-code.max-retries` | `APP_SHORT_CODE_MAX_RETRIES` | `5` | Max collision retries when generating codes |
| `DB_HOST` | `DB_HOST` | `localhost` | PostgreSQL host (`postgres` profile) |
| `DB_PORT` | `DB_PORT` | `5432` | PostgreSQL port (`postgres` profile) |
| `DB_NAME` | `DB_NAME` | `urlshortener` | PostgreSQL database name (`postgres` profile) |
| `DB_USER` | `DB_USER` | `postgres` | PostgreSQL username (`postgres` profile) |
| `DB_PASSWORD` | `DB_PASSWORD` | `postgres` | PostgreSQL password (`postgres` profile) |

---

## API Reference

### Create a Short URL

`POST /api/v1/urls`

**Request Body**

```json
{
  "originalUrl": "https://spring.io/projects/spring-boot",
  "customAlias": "spring-boot",
  "ttlDays": 30
}
```

- `originalUrl` *(required)*: Valid `http` or `https` URL, max `2048` characters.
- `customAlias` *(optional)*: `3–32` characters (`[a-zA-Z0-9_-]`).
- `ttlDays` *(optional)*: Integer `1–3650` days until expiration.
- `expiresAt` *(optional)*: Future ISO-8601 UTC timestamp (cannot be combined with `ttlDays`).

**Response (`201 Created`)**

```json
{
  "id": 1,
  "shortCode": "spring-boot",
  "shortUrl": "http://localhost:8080/spring-boot",
  "originalUrl": "https://spring.io/projects/spring-boot",
  "customAlias": true,
  "createdAt": "2026-12-04T11:39:20.123Z",
  "expiresAt": "2027-01-03T11:39:20.123Z",
  "lastAccessedAt": null,
  "clickCount": 0,
  "expired": false
}
```

### Redirect to Original URL

`GET /{shortCode}`

Returns `302 Found` with a `Location` header pointing to `originalUrl`, increments `clickCount`, updates `lastAccessedAt`, and persists a `ClickEvent`.

```bash
curl -i http://localhost:8080/spring-boot
```

### Get URL Metadata

`GET /api/v1/urls/{shortCode}`

Returns `200 OK` with the `UrlResponse` object for the given `shortCode`.

### Get Click Analytics

`GET /api/v1/urls/{shortCode}/stats`

Returns `200 OK` with link metadata and up to the **10 most recent click events**:

```json
{
  "url": {
    "id": 1,
    "shortCode": "spring-boot",
    "shortUrl": "http://localhost:8080/spring-boot",
    "originalUrl": "https://spring.io/projects/spring-boot",
    "customAlias": true,
    "createdAt": "2026-12-04T11:39:20.123Z",
    "expiresAt": "2027-01-03T11:39:20.123Z",
    "lastAccessedAt": "2026-12-04T11:42:10.456Z",
    "clickCount": 1,
    "expired": false
  },
  "recentClicks": [
    {
      "clickedAt": "2026-12-04T11:42:10.456Z",
      "userAgent": "curl/8.7.1",
      "referer": null
    }
  ]
}
```

### List Shortened URLs

`GET /api/v1/urls?page=0&size=20`

Returns a Spring Data `Page<UrlResponse>` sorted by `createdAt` descending by default.

### Delete a Short URL

`DELETE /api/v1/urls/{shortCode}`

Deletes the URL mapping and its associated click events, returning `204 No Content`.

### Error Responses

All errors return a consistent JSON `ApiError` body:

| Status | Cause |
| --- | --- |
| `400 Bad Request` | Validation failure (`fieldErrors` populated), invalid URL syntax/scheme, reserved alias, or conflicting `expiresAt` + `ttlDays` |
| `404 Not Found` | `shortCode` does not exist |
| `409 Conflict` | `customAlias` is already in use |
| `410 Gone` | Short URL has passed its `expiresAt` timestamp |

```json
{
  "timestamp": "2026-12-04T11:45:00.000Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Validation failed",
  "path": "/api/v1/urls",
  "fieldErrors": {
    "customAlias": "customAlias must be between 3 and 32 characters"
  }
}
```

---

## Database Schema

- **`short_urls`**: `id`, `short_code` (unique indexed), `original_url`, `is_custom_alias`, `created_at` (indexed), `expires_at`, `last_accessed_at`, `click_count`.
- **`click_events`**: `id`, `short_url_id` (foreign key to `short_urls.id`), `clicked_at`, `user_agent`, `referer`.

---

## Web UI, Health & Console

| Endpoint | Purpose |
| --- | --- |
| `http://localhost:8080/` | Built-in web dashboard to shorten, copy, and delete links |
| `http://localhost:8080/actuator/health` | Spring Boot Actuator health endpoint |
| `http://localhost:8080/h2-console` | H2 web console (default profile; JDBC URL: `jdbc:h2:mem:urlshortener`, user: `sa`, empty password) |

---

## Testing

Run the full unit and integration test suite:

```bash
mvn clean test
```

Test coverage includes:
- **`ShortCodeGeneratorTest`**: Base62 format, length guarantees, and invalid-length handling.
- **`UrlServiceTest`**: Code generation, duplicate/reserved alias rejection, URL scheme validation, and expiration conflict checks.
- **`UrlShortenerIntegrationTest`**: End-to-end `MockMvc` tests for link creation, `302` redirection, click analytics recording, `409` duplicate alias conflicts, `410` expired links, `400` validation errors, and deletion (`404` afterward).
