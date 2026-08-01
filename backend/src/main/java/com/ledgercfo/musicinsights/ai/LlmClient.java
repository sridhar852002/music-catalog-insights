package com.ledgercfo.musicinsights.ai;

/**
 * Minimal abstraction over a chat-completion provider.
 *
 * <p>Keeping the surface this small is what lets the AI feature degrade gracefully: when
 * no key is configured {@link #isEnabled()} is false and callers fall back to the
 * deterministic path, and swapping NVIDIA NIM for another provider is a one-class change.
 */
public interface LlmClient {

    /**
     * @return the model's message content, never null
     * @throws com.ledgercfo.musicinsights.common.ApiException.UpstreamUnavailable if the
     *         provider is unreachable, errors, or returns an unusable response
     */
    String complete(String systemPrompt, String userPrompt);

    boolean isEnabled();

    String modelName();

    String providerName();
}
