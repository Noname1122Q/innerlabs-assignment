package com.innerlabs.prompt_backend.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class PromptResponse {
    private Long promptId;
    private String promptText;
    private String responseText;
    private String provider;
    private Integer tokensUsed;
    private Long durationMs;
    private LocalDateTime createdAt;
}
