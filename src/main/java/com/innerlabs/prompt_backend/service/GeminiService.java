package com.innerlabs.prompt_backend.service;

import com.innerlabs.prompt_backend.dto.GeminiApiResponse;
import com.innerlabs.prompt_backend.entity.ErrorLog;
import com.innerlabs.prompt_backend.entity.Prompt;
import com.innerlabs.prompt_backend.exception.GeminiApiException;
import com.innerlabs.prompt_backend.repository.ErrorLogRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Recover;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.time.Duration;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
public class GeminiService {
    @Autowired
    private WebClient geminiWebClient;
    @Autowired
    private ErrorLogRepository errorLogRepository;
    @Value("${gemini.api.key}")
    private String apiKey;
    @Value("${gemini.api.model}")
    private String model;
    @Value("${gemini.api.timeout-seconds}")
    private int timeoutSeconds;

    @Retryable(
        retryFor = { GeminiApiException.class },
        maxAttempts = 3,
        backoff = @Backoff(delay = 1000, multiplier = 2.0) // 1s, 2s, 4s
    )
    public GeminiApiResponse callGemini(String promptText, Prompt prompt) {
        log.info("Calling Gemini API for prompt ID: {}", prompt.getId());

        long startTime = System.currentTimeMillis();
        Map<String, Object> requestBody = buildRequestBody(promptText);

        try {
            GeminiApiResponse response = geminiWebClient.post()
                .uri("/models/" + model + ":generateContent?key=" + apiKey)
                .bodyValue(requestBody)
                .retrieve()
                .onStatus(HttpStatusCode::is4xxClientError, clientResponse -> {
                    // 4xx = your fault (bad key, bad request) — don't retry
                    return clientResponse.bodyToMono(String.class).map(body -> new GeminiApiException("CLIENT_ERROR", body, false));
                })
                .onStatus(HttpStatusCode::is5xxServerError, clientResponse -> {
                    // 5xx = Gemini's fault — DO retry
                    return clientResponse.bodyToMono(String.class).map(body -> new GeminiApiException("SERVER_ERROR", body, true));
                })
                .bodyToMono(GeminiApiResponse.class)
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .block(); // block() converts async to sync for now

            long duration = System.currentTimeMillis() - startTime;
            log.info("Gemini API responded in {}ms", duration);
            return response;
        } catch (WebClientResponseException e) {
            logError(prompt, "API_ERROR", e.getMessage(), e);
            throw new GeminiApiException("API_ERROR", e.getMessage(), true);
        } catch (Exception e) {
            logError(prompt, "UNKNOWN_ERROR", e.getMessage(), e);
            throw new GeminiApiException("UNKNOWN_ERROR", e.getMessage(), false);
        }

    }

    @Recover // Called when all retries are exhausted
    public GeminiApiResponse recoverFromGeminiFailure(GeminiApiException e, String promptText, Prompt prompt) {
        log.error("All {} retries exhausted for prompt ID: {}", 3, prompt.getId());
        logError(prompt, "MAX_RETRIES_EXCEEDED", e.getMessage(), e);
        throw new GeminiApiException("MAX_RETRIES_EXCEEDED",
                "API failed after 3 attempts: " + e.getMessage(), false);
    }

    private Map<String, Object> buildRequestBody(String promptText) {
        return Map.of("contents", List.of(Map.of("parts", List.of(Map.of("text", promptText)))));
    }

    private void logError(Prompt prompt, String errorType, String message, Exception e) {
        ErrorLog errorLog = new ErrorLog();
        errorLog.setPrompt(prompt);
        errorLog.setErrorType(errorType);
        errorLog.setErrorMessage(message);
        errorLog.setStackTrace(getStackTrace(e));
        errorLogRepository.save(errorLog);
    }

    private String getStackTrace(Exception e) {
        StringWriter sw = new StringWriter();
        e.printStackTrace(new PrintWriter(sw));
        return sw.toString().substring(0, Math.min(sw.toString().length(), 5000));
    }


}