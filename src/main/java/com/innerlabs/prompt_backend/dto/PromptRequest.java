package com.innerlabs.prompt_backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class PromptRequest {
    @NotBlank(message = "Prompt text cannot be empty")
    @Size(max = 10000, message = "Prompt too long")
    private String promptText;
}

