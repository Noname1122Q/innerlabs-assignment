# AI Prompt Backend

A Spring Boot backend that accepts user prompts, routes them through the **Google Gemini API**, persists every response, and exposes a clean REST interface for history retrieval and error auditing.

---

## Table of Contents

- [Architecture](#architecture)
- [Tech Stack](#tech-stack)
- [Project Structure](#project-structure)
- [Getting Started](#getting-started)
- [API Reference](#api-reference)
- [Error Handling & Retry Logic](#error-handling--retry-logic)
- [Database Schema](#database-schema)
- [Configuration](#configuration)

---

## Architecture

The system follows a **strict layered architecture** where each layer has one responsibility and only talks to the layer directly below it.

```
Client (Postman)
      │
      ▼
┌─────────────────────┐
│   PromptController  │  ← HTTP only: routing, request parsing, response status
└─────────┬───────────┘
          │
          ▼
┌─────────────────────┐
│    PromptService    │  ← All business logic: orchestrates the full flow
└──────┬──────────────┘
       │              │
       ▼              ▼
┌────────────┐  ┌──────────────────┐
│GeminiService│  │  Repositories    │  ← DB access: no logic, just queries
└─────┬──────┘  └──────────────────┘
      │                │
      ▼                ▼
┌───────────┐    ┌───────────┐
│ Gemini API│    │   MySQL   │
└───────────┘    └───────────┘
```

### Request Lifecycle

Every `POST /api/v1/prompts` request flows through these steps in order:

1. **Controller** receives and validates the request body (`@Valid`)
2. **PromptService** saves the prompt to the DB *before* calling the API — this ensures a record exists even if the API call fails, and error logs can always reference a prompt ID
3. **GeminiService** makes the HTTP call to Gemini via `WebClient`, with `@Retryable` handling transient failures transparently
4. **PromptService** extracts the response text, records tokens used and call duration, then saves an `AiResponse` row
5. A structured `PromptResponse` DTO is returned to the client — internal DB IDs and entity shapes are never exposed directly

### Why save the prompt before the API call?

Most systems call the API first and only persist on success. This project deliberately inverts that. By saving the prompt first:
- Failed calls are traceable — `error_logs` always has a `prompt_id` to reference
- Retry attempts are auditable per prompt
- It opens the door to async processing later (job queue picks up un-answered prompts)

### Retry Strategy

Not all failures are equal. The `GeminiService` distinguishes between:

| Error Type | Retried? | Reason |
|---|---|---|
| `5xx` Server Error | Yes | Gemini's fault — transient, worth retrying |
| Timeout | Yes | Network blip — transient |
| `4xx` Client Error | No | Bad API key, malformed request — retrying won't help |
| `429` Rate Limit | No | Back-off should be handled at a higher level |

Retries use **exponential backoff**: 1s → 2s → 4s (3 attempts total). If all fail, `@Recover` fires, logs the final failure to `error_logs`, and returns a `503` to the client.

### Error Logging Design

Errors are written to a dedicated `error_logs` table rather than just application logs. This means:
- Failed calls are queryable by prompt ID
- Retry attempt number is recorded on each row
- Stack traces are stored (truncated to 5000 chars) for debugging
- Operations teams can audit failure patterns without reading log files

---

## Tech Stack

| Layer | Technology |
|---|---|
| Language | Java 17 |
| Framework | Spring Boot 3.x |
| Build Tool | Maven |
| Database | MySQL |
| ORM | Spring Data JPA + Hibernate |
| HTTP Client | Spring WebClient (WebFlux) |
| AI Provider | Google Gemini (`gemini-1.5-flash`) |
| Retry | Spring Retry (`@Retryable`) |
| Logging | SLF4J + Logback |
| Validation | Jakarta Bean Validation (`@Valid`, `@NotBlank`) |
| Boilerplate Reduction | Lombok |

---

## Project Structure

```
src/main/java/com/yourname/aipromptbackend/
├── AiPromptBackendApplication.java   # Entry point — @EnableRetry lives here
├── controller/
│   └── PromptController.java         # REST endpoints — thin layer, no logic
├── service/
│   ├── PromptService.java            # Business logic + DB orchestration
│   └── GeminiService.java            # Gemini API client + retry handling
├── repository/
│   ├── PromptRepository.java
│   ├── AiResponseRepository.java
│   └── ErrorLogRepository.java
├── entity/
│   ├── Prompt.java
│   ├── AiResponse.java
│   └── ErrorLog.java
├── dto/
│   ├── PromptRequest.java            # Inbound: what the client sends
│   ├── PromptResponse.java           # Outbound: what the API returns
│   └── GeminiApiResponse.java        # Maps Gemini's raw JSON response
├── config/
│   └── WebClientConfig.java          # WebClient bean with timeout config
└── exception/
    ├── GeminiApiException.java        # Typed exception: errorType + retryable flag
    └── GlobalExceptionHandler.java    # @RestControllerAdvice — central error mapping
```

---

## Getting Started

### Prerequisites

- Java 17+
- Maven
- MySQL (running locally)
- A [Gemini API key](https://aistudio.google.com) (free)

### 1. Create the database

```sql
CREATE DATABASE IF NOT EXISTS aiprompt;
```

### 2. Configure credentials

Edit `src/main/resources/application.yml`:

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/aiprompt?createDatabaseIfNotExist=true&useSSL=false&serverTimezone=UTC
    username: root
    password: your_mysql_password

gemini:
  api:
    key: YOUR_GEMINI_API_KEY_HERE
```

### 3. Run

```bash
mvn spring-boot:run
```

Hibernate will auto-create the three tables (`prompts`, `ai_responses`, `error_logs`) on first boot. The server starts on `http://localhost:8080`.

---

## API Reference

### Submit a Prompt

```
POST /api/v1/prompts
Content-Type: application/json
```

**Request body:**
```json
{
  "promptText": "Explain the concept of REST APIs in 2 sentences."
}
```

**Response `201 Created`:**
```json
{
  "promptId": 1,
  "promptText": "Explain the concept of REST APIs in 2 sentences.",
  "responseText": "REST APIs are...",
  "provider": "GEMINI",
  "tokensUsed": 145,
  "durationMs": 1243,
  "createdAt": "2024-01-15T14:30:22"
}
```

---

### Get Response History for a Prompt

```
GET /api/v1/prompts/{id}/history
```

Returns all historical AI responses for a given prompt ID, newest first.

**Response `200 OK`:**
```json
[
  {
    "promptId": 1,
    "promptText": "Explain REST APIs...",
    "responseText": "...",
    "provider": "GEMINI",
    "tokensUsed": 145,
    "durationMs": 1243,
    "createdAt": "2024-01-15T14:30:22"
  }
]
```

---

### Health Check

```
GET /api/v1/prompts
```

Returns `200 OK` with a plain text confirmation that the server is running.

---

### Error Responses

| Scenario | Status | Body |
|---|---|---|
| Empty or missing prompt | `400` | `{ "promptText": "Prompt text cannot be empty" }` |
| Prompt exceeds 10,000 chars | `400` | `{ "promptText": "Prompt too long" }` |
| Prompt ID not found | `500` | `{ "error": "INTERNAL_ERROR", "message": "..." }` |
| Gemini client error (4xx) | `400` | `{ "error": "CLIENT_ERROR", "message": "..." }` |
| Gemini server error / all retries exhausted | `503` | `{ "error": "MAX_RETRIES_EXCEEDED", "message": "..." }` |

---

## Error Handling & Retry Logic

```
Attempt 1 → Gemini API  [timeout]
            wait 1s
Attempt 2 → Gemini API  [500 error]
            wait 2s
Attempt 3 → Gemini API  [timeout]
            ↓
@Recover fires → logs to error_logs table → returns 503 to client
```

Every failure at every attempt is written to `error_logs` with the error type, message, stack trace, and attempt number. This gives full visibility into what went wrong and when, without relying on application log files.

---

## Database Schema

```sql
-- Stores each submitted prompt
CREATE TABLE prompts (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    prompt_text TEXT NOT NULL,
    created_at  DATETIME
);

-- Stores each AI response (one prompt can have many)
CREATE TABLE ai_responses (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    prompt_id     BIGINT NOT NULL,
    response_text TEXT,
    provider      VARCHAR(50),
    tokens_used   INT,
    duration_ms   BIGINT,
    created_at    DATETIME,
    FOREIGN KEY (prompt_id) REFERENCES prompts(id)
);

-- Stores every failed API call attempt
CREATE TABLE error_logs (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    prompt_id     BIGINT,
    error_type    VARCHAR(100),
    error_message TEXT,
    stack_trace   TEXT,
    retry_attempt INT,
    created_at    DATETIME,
    FOREIGN KEY (prompt_id) REFERENCES prompts(id)
);
```

> Tables are auto-created by Hibernate on startup (`ddl-auto: update`). The SQL above is for reference only.

---

## Configuration

All tuneable values live in `application.yml` — nothing is hardcoded.

| Key | Default | Description |
|---|---|---|
| `gemini.api.key` | — | Your Gemini API key |
| `gemini.api.model` | `gemini-1.5-flash` | Model to use |
| `gemini.api.timeout-seconds` | `30` | WebClient read timeout |
| `gemini.api.max-retries` | `3` | Max retry attempts on transient failures |
| `server.port` | `8080` | HTTP port |
| `spring.jpa.show-sql` | `true` | Log every SQL statement (disable in prod) |