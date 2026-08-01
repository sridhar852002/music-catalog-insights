package com.ledgercfo.musicinsights.ai;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * These cover the shapes GLM-5.2 actually emits through NIM. Because the feature
 * deliberately does not rely on {@code response_format}, this extractor is the only thing
 * standing between a chatty model and a parse failure.
 */
class JsonExtractorTest {

    @Test
    @DisplayName("extracts a bare JSON object")
    void extractsBareObject() {
        assertThat(JsonExtractor.extractJsonObject("{\"minRating\":4}"))
                .isEqualTo("{\"minRating\":4}");
    }

    @Test
    @DisplayName("extracts JSON from a ```json fenced block")
    void extractsFromCodeFence() {
        String raw = """
                Here is the plan:
                ```json
                {"genres":["Jazz"],"releasedFromYear":1950}
                ```
                """;
        assertThat(JsonExtractor.extractJsonObject(raw))
                .isEqualTo("{\"genres\":[\"Jazz\"],\"releasedFromYear\":1950}");
    }

    @Test
    @DisplayName("ignores a reasoning <think> block that itself contains braces")
    void ignoresThinkBlock() {
        String raw = """
                <think>The user wants jazz. Maybe {"genres":["Rock"]}? No, jazz.</think>
                {"genres":["Jazz"]}
                """;
        assertThat(JsonExtractor.extractJsonObject(raw)).isEqualTo("{\"genres\":[\"Jazz\"]}");
    }

    @Test
    @DisplayName("returns null when the model ran out of tokens mid-reasoning")
    void returnsNullForUnclosedThink() {
        String raw = "<think>Let me consider the genres the user might mean";
        assertThat(JsonExtractor.extractJsonObject(raw)).isNull();
    }

    @Test
    @DisplayName("handles braces inside string values")
    void handlesBracesInsideStrings() {
        String raw = "{\"titleContains\":\"Album {Deluxe}\",\"limit\":10}";
        assertThat(JsonExtractor.extractJsonObject(raw)).isEqualTo(raw);
    }

    @Test
    @DisplayName("handles escaped quotes inside string values")
    void handlesEscapedQuotes() {
        String raw = "{\"titleContains\":\"say \\\"hello\\\"\"}";
        assertThat(JsonExtractor.extractJsonObject(raw)).isEqualTo(raw);
    }

    @Test
    @DisplayName("extracts a nested object correctly")
    void extractsNestedObject() {
        String raw = "prefix {\"a\":{\"b\":1},\"c\":2} suffix";
        assertThat(JsonExtractor.extractJsonObject(raw)).isEqualTo("{\"a\":{\"b\":1},\"c\":2}");
    }

    @Test
    @DisplayName("returns null when there is no JSON at all")
    void returnsNullWhenNoJson() {
        assertThat(JsonExtractor.extractJsonObject("I cannot help with that.")).isNull();
        assertThat(JsonExtractor.extractJsonObject("")).isNull();
        assertThat(JsonExtractor.extractJsonObject(null)).isNull();
    }

    @Test
    @DisplayName("returns null for an unterminated object")
    void returnsNullForUnbalanced() {
        assertThat(JsonExtractor.extractJsonObject("{\"a\":1")).isNull();
    }

    @Test
    @DisplayName("stripReasoning removes think blocks but keeps prose")
    void stripReasoningKeepsProse() {
        String raw = "<think>hmm</think>You have four Radiohead albums.";
        assertThat(JsonExtractor.stripReasoning(raw)).isEqualTo("You have four Radiohead albums.");
    }
}
