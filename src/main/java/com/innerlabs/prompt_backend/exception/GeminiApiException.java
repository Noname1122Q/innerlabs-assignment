package com.innerlabs.prompt_backend.exception;

public class GeminiApiException extends RuntimeException {
    private final String errorType;
    private final boolean retryable;
    public GeminiApiException(String errorType, String message, boolean retryable)
    {
        super(message);
        this.errorType = errorType;
        this.retryable = retryable;
    }
    public String getErrorType() { return errorType; }
    public boolean isRetryable() { return retryable; }
}