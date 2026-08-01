package com.ledgercfo.musicinsights.ai;

import com.ledgercfo.musicinsights.ai.dto.AiDtos.ChatCompletionRequest;
import com.ledgercfo.musicinsights.ai.dto.AiDtos.ChatCompletionResponse;
import com.ledgercfo.musicinsights.ai.dto.AiDtos.ChatMessage;
import com.ledgercfo.musicinsights.common.ApiException;
import com.ledgercfo.musicinsights.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.List;

/**
 * Chat-completion client for NVIDIA NIM.
 *
 * <p>NIM exposes an OpenAI-compatible {@code POST /v1/chat/completions}, so the wire
 * format here is the standard one: a bearer {@code nvapi-} key and a
 * {@code {model, messages, temperature, top_p, max_tokens}} body.
 *
 * <p>Deliberately conservative in two places. It does not send {@code response_format},
 * because structured-output support varies by hosted model and a 400 there would break
 * the feature for no gain &mdash; JSON is requested in the prompt and recovered by
 * {@link JsonExtractor} instead. And it never lets a provider failure become a 500: every
 * error is normalised to {@code UPSTREAM_UNAVAILABLE}, which the service layer catches to
 * fall back to the deterministic path.
 */
@Component
public class NvidiaNimClient implements LlmClient {

    private static final Logger log = LoggerFactory.getLogger(NvidiaNimClient.class);

    private final RestClient restClient;
    private final AppProperties.Ai config;

    public NvidiaNimClient(RestClient aiRestClient, AppProperties properties) {
        this.restClient = aiRestClient;
        this.config = properties.ai();

        if (!config.isConfigured()) {
            log.info("NVIDIA NIM API key not set - AI endpoints will run on the "
                    + "deterministic fallback. Set NVIDIA_NIM_API_KEY to enable {}.",
                    config.model());
        }
    }

    @Override
    public String complete(String systemPrompt, String userPrompt) {
        if (!isEnabled()) {
            throw new ApiException.UpstreamUnavailable(
                    "No LLM API key is configured", null);
        }

        ChatCompletionRequest request = new ChatCompletionRequest(
                config.model(),
                List.of(ChatMessage.system(systemPrompt), ChatMessage.user(userPrompt)),
                config.temperature(),
                config.topP(),
                config.maxTokens(),
                false);

        try {
            ChatCompletionResponse response = restClient.post()
                    .uri("/chat/completions")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + config.apiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(ChatCompletionResponse.class);

            return extractContent(response);

        } catch (ResourceAccessException ex) {
            log.warn("NVIDIA NIM request timed out: {}", ex.getMessage());
            throw new ApiException.UpstreamUnavailable(
                    "The AI service did not respond in time", ex);
        } catch (RestClientException ex) {
            // Covers 4xx/5xx from NIM: bad key, unknown model, rate limit, outage.
            log.warn("NVIDIA NIM request failed: {}", ex.getMessage());
            throw new ApiException.UpstreamUnavailable(
                    "The AI service returned an error", ex);
        }
    }

    private String extractContent(ChatCompletionResponse response) {
        if (response == null || response.choices() == null || response.choices().isEmpty()) {
            throw new ApiException.UpstreamUnavailable(
                    "The AI service returned an empty response", null);
        }

        var message = response.choices().getFirst().message();
        if (message == null || message.content() == null || message.content().isBlank()) {
            /*
             * A reasoning model that exhausts max_tokens inside its thinking block returns
             * empty content with the reasoning populated. Treating that as an upstream
             * failure is right: there is no answer to parse.
             */
            if (message != null && message.reasoning_content() != null) {
                log.debug("NIM returned reasoning but no content (likely hit max_tokens)");
            }
            throw new ApiException.UpstreamUnavailable(
                    "The AI service returned no usable content", null);
        }

        return message.content();
    }

    @Override
    public boolean isEnabled() {
        return config.isConfigured();
    }

    @Override
    public String modelName() {
        return config.model();
    }

    @Override
    public String providerName() {
        return config.provider() == null ? "nvidia-nim" : config.provider();
    }
}
