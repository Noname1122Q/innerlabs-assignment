package com.innerlabs.prompt_backend.service;

import com.innerlabs.prompt_backend.dto.GeminiApiResponse;
import com.innerlabs.prompt_backend.dto.PromptRequest;
import com.innerlabs.prompt_backend.dto.PromptResponse;
import com.innerlabs.prompt_backend.entity.AiResponse;
import com.innerlabs.prompt_backend.entity.Prompt;
import com.innerlabs.prompt_backend.exception.GeminiApiException;
import com.innerlabs.prompt_backend.repository.AiResponseRepository;
import com.innerlabs.prompt_backend.repository.PromptRepository;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@Slf4j
@Transactional
public class PromptService {
    @Autowired
    private PromptRepository promptRepository;
    @Autowired private AiResponseRepository aiResponseRepository;
    @Autowired private GeminiService geminiService;

    public PromptResponse submitPrompt(PromptRequest request) {
        log.info("Processing prompt: {}", request.getPromptText().substring(0, Math.min(50, request.getPromptText().length())) + "...");

        // Save the prompt (or reuse if identical text exists)
        Prompt prompt = promptRepository
                .findByPromptText(request.getPromptText())
                .orElseGet(() -> {
                    Prompt newPrompt = new Prompt();
                    newPrompt.setPromptText(request.getPromptText());
                    return promptRepository.save(newPrompt);
                });

        // Call Gemini (retry logic is inside GeminiService)
        long startTime = System.currentTimeMillis();
        GeminiApiResponse geminiResponse = geminiService.callGemini(
                request.getPromptText(), prompt
        );
        long durationMs = System.currentTimeMillis() - startTime;

        // Extract the text from the response
        String responseText = extractText(geminiResponse);
        Integer tokensUsed = geminiResponse.getUsageMetadata() != null
                ? geminiResponse.getUsageMetadata().getTotalTokenCount() : null;

        // Save the response to the database
        AiResponse aiResponse = new AiResponse();
        aiResponse.setPrompt(prompt);
        aiResponse.setResponseText(responseText);
        aiResponse.setProvider("GEMINI");
        aiResponse.setTokensUsed(tokensUsed);
        aiResponse.setDurationMs(durationMs);
        aiResponseRepository.save(aiResponse);
        log.info("Saved response for prompt ID: {}, tokens used: {}",
                prompt.getId(), tokensUsed);

        // Return structured response
        return PromptResponse.builder()
                .promptId(prompt.getId())
                .promptText(prompt.getPromptText())
                .responseText(responseText)
                .provider("GEMINI")
                .tokensUsed(tokensUsed)
                .durationMs(durationMs)
                .createdAt(aiResponse.getCreatedAt())
                .build();
    }

    /**
     * Get all historical responses for a prompt ID.
     */

    @Transactional(readOnly = true)
    public List<PromptResponse> getHistory(Long promptId) {
        Prompt prompt = promptRepository.findById(promptId)
                .orElseThrow(() -> new RuntimeException("Prompt not found: " + promptId));

        return aiResponseRepository
                .findByPromptIdOrderByCreatedAtDesc(promptId)
                .stream()
                .map(r -> PromptResponse.builder()
                        .promptId(promptId)
                        .promptText(prompt.getPromptText())
                        .responseText(r.getResponseText())
                        .provider(r.getProvider())
                        .tokensUsed(r.getTokensUsed())
                        .durationMs(r.getDurationMs())
                        .createdAt(r.getCreatedAt())
                        .build())
                .collect(Collectors.toList());
    }

    private String extractText(GeminiApiResponse response) {
        if (response == null || response.getCandidates() == null
                || response.getCandidates().isEmpty()) {
            throw new GeminiApiException("EMPTY_RESPONSE", "No candidates returned", false);
        }
        return response.getCandidates().get(0)
                .getContent().getParts().get(0).getText();
    }
}