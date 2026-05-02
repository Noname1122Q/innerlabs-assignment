package com.innerlabs.prompt_backend.dto;

import lombok.Data;

import java.util.List;

@Data
public class GeminiApiResponse {
    private List<Candidate> candidates;
    private UsageMetadata usageMetadata;
    @Data public static class Candidate {
        private Content content;
        private String finishReason;
    }
    @Data public static class Content {
        private List<Part> parts;
    }
    @Data public static class Part {
        private String text;
    }
    @Data public static class UsageMetadata {
        private Integer totalTokenCount;
        private Integer promptTokenCount;
        private Integer candidatesTokenCount;
    }
}
