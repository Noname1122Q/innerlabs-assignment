package com.innerlabs.prompt_backend.controller;

import com.innerlabs.prompt_backend.dto.PromptRequest;
import com.innerlabs.prompt_backend.dto.PromptResponse;
import com.innerlabs.prompt_backend.service.PromptService;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/prompts")
@Slf4j
public class PromptController {
    @Autowired
    private PromptService promptService;

    // POST /api/v1/prompts - Submit a prompt and get an AI response.
    @PostMapping
    public ResponseEntity<PromptResponse> submitPrompt(
            @Valid @RequestBody PromptRequest request) {
        log.info("Received prompt submission request");
        PromptResponse response = promptService.submitPrompt(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    // GET /api/v1/prompts/{id}/history - Get all historical responses for a prompt.
    @GetMapping("/{id}/history")
    public ResponseEntity<List<PromptResponse>> getHistory(@PathVariable Long id)
    {
        List<PromptResponse> history = promptService.getHistory(id);
        return ResponseEntity.ok(history);
    }

    // GET /api/v1/prompts - Health check + list all prompts.
    @GetMapping
    public ResponseEntity<String> health() {
        return ResponseEntity.ok("AI Prompt Backend is running");
    }
}