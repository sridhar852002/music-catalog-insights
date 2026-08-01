package com.ledgercfo.musicinsights.ai.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.ledgercfo.musicinsights.library.dto.LibraryDtos.LibraryAlbumResponse;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Payloads for the AI endpoints. */
public final class AiDtos {

    private AiDtos() {
    }

    public record NlQueryRequest(
            @NotBlank(message = "question is required")
            @Size(min = 3, max = 500, message = "must be between 3 and 500 characters")
            String question) {
    }

    /**
     * The structured, validated query plan the model is asked to produce.
     *
     * <p>This record is the security boundary of the whole feature. The model never emits
     * SQL, JPQL or a predicate string &mdash; it emits values for these known fields, and
     * {@code LibrarySpecifications} turns them into a parameterised JPA Specification
     * that is always additionally scoped to the calling user. A hallucinated or hostile
     * value can therefore only ever produce a wrong-but-safe filter over the caller's own
     * rows; it cannot reach another user's data or the wider schema.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record LibraryQueryFilter(
            String titleContains,
            String artistContains,
            List<String> genres,
            Integer releasedFromYear,
            Integer releasedToYear,
            Integer minTrackCount,
            Integer maxTrackCount,
            Integer minRating,
            Integer maxRating,
            Boolean unratedOnly,
            String notesContains,
            String sortBy,
            String sortDirection,
            Integer limit) {

        public static LibraryQueryFilter empty() {
            return new LibraryQueryFilter(null, null, null, null, null, null, null,
                    null, null, null, null, null, null, null);
        }
    }

    public record NlQueryResponse(
            String question,
            /** Plain-English restatement of the filter that actually ran. */
            String interpretation,
            /** Narrative answer, grounded in the rows that matched. */
            String answer,
            LibraryQueryFilter filter,
            int matchCount,
            List<LibraryAlbumResponse> results,
            /** "llm" when GLM-5.2 produced the plan, "fallback" when the rule parser did. */
            String plannedBy,
            /** Surfaced in the UI so a degraded run is never mistaken for a real one. */
            String notice) {
    }

    public record InsightsResponse(
            String summary,
            List<String> highlights,
            List<String> recommendations,
            String generatedBy,
            String notice) {
    }

    public record AiStatusResponse(boolean enabled, String provider, String model) {
    }

    // --- NVIDIA NIM (OpenAI-compatible) wire format --------------------------------

    public record ChatMessage(String role, String content) {

        public static ChatMessage system(String content) {
            return new ChatMessage("system", content);
        }

        public static ChatMessage user(String content) {
            return new ChatMessage("user", content);
        }
    }

    public record ChatCompletionRequest(
            String model,
            List<ChatMessage> messages,
            double temperature,
            @com.fasterxml.jackson.annotation.JsonProperty("top_p") double topP,
            @com.fasterxml.jackson.annotation.JsonProperty("max_tokens") int maxTokens,
            boolean stream) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ChatCompletionResponse(List<Choice> choices) {

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Choice(ResponseMessage message, String finish_reason) {
        }

        /**
         * GLM-5.2 is a reasoning model: NIM may return its chain of thought in a separate
         * {@code reasoning_content} field (and/or inline {@code <think>} tags). We bind it
         * so it can be logged at DEBUG, but only {@code content} is ever parsed.
         */
        @JsonIgnoreProperties(ignoreUnknown = true)
        public record ResponseMessage(String role, String content, String reasoning_content) {
        }
    }
}
