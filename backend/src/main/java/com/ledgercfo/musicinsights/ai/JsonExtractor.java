package com.ledgercfo.musicinsights.ai;

import java.util.regex.Pattern;

/**
 * Pulls a JSON object out of free-form model output.
 *
 * <p>NVIDIA NIM's documented surface is OpenAI-compatible, but structured-output support
 * ({@code response_format}) is not guaranteed for every hosted model, so this feature
 * does not depend on it. Instead the prompt asks for JSON and this class recovers it from
 * whatever wrapping the model adds &mdash; which for a reasoning model like GLM-5.2 is
 * typically a {@code <think>} block, a {@code ```json} fence, or a sentence of preamble.
 *
 * <p>Being liberal here is what keeps the feature working across model swaps; the parsed
 * result is still strictly validated downstream, so leniency at this stage costs nothing.
 */
final class JsonExtractor {

    private static final Pattern THINK_BLOCK =
            Pattern.compile("<think>.*?</think>", Pattern.DOTALL | Pattern.CASE_INSENSITIVE);

    /** An unterminated <think> (model hit the token cap mid-thought) leaves no JSON at all. */
    private static final Pattern UNCLOSED_THINK =
            Pattern.compile("<think>.*", Pattern.DOTALL | Pattern.CASE_INSENSITIVE);

    private static final Pattern CODE_FENCE =
            Pattern.compile("```(?:json)?\\s*(.*?)```", Pattern.DOTALL | Pattern.CASE_INSENSITIVE);

    private JsonExtractor() {
    }

    /**
     * @return the first balanced JSON object in {@code raw}, or {@code null} if there
     * isn't one
     */
    static String extractJsonObject(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }

        String cleaned = THINK_BLOCK.matcher(raw).replaceAll("");
        cleaned = UNCLOSED_THINK.matcher(cleaned).replaceAll("");

        var fence = CODE_FENCE.matcher(cleaned);
        if (fence.find()) {
            String fenced = fence.group(1).trim();
            String balanced = firstBalancedObject(fenced);
            if (balanced != null) {
                return balanced;
            }
        }

        return firstBalancedObject(cleaned);
    }

    /**
     * Scans for the first {@code {...}} whose braces balance, ignoring braces that appear
     * inside string literals (album titles and notes routinely contain them).
     */
    private static String firstBalancedObject(String text) {
        int start = text.indexOf('{');
        if (start < 0) {
            return null;
        }

        int depth = 0;
        boolean inString = false;
        boolean escaped = false;

        for (int i = start; i < text.length(); i++) {
            char c = text.charAt(i);

            if (inString) {
                if (escaped) {
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else if (c == '"') {
                    inString = false;
                }
                continue;
            }

            switch (c) {
                case '"' -> inString = true;
                case '{' -> depth++;
                case '}' -> {
                    depth--;
                    if (depth == 0) {
                        return text.substring(start, i + 1);
                    }
                }
                default -> {
                    // no-op
                }
            }
        }

        return null;
    }

    /** Strips reasoning wrappers from prose output (no JSON involved). */
    static String stripReasoning(String raw) {
        if (raw == null) {
            return "";
        }
        String cleaned = THINK_BLOCK.matcher(raw).replaceAll("");
        cleaned = UNCLOSED_THINK.matcher(cleaned).replaceAll("");
        return cleaned.trim();
    }
}
