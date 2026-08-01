package com.ledgercfo.musicinsights.search;

import com.ledgercfo.musicinsights.common.ApiException;
import com.ledgercfo.musicinsights.config.AppProperties;
import com.ledgercfo.musicinsights.search.dto.SearchDtos.ITunesResponse;
import com.ledgercfo.musicinsights.search.dto.SearchDtos.ITunesResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.List;

/**
 * Thin, cached proxy over the public iTunes Search API.
 *
 * <p>Two reasons the frontend never calls Apple directly: it lets us normalise the
 * response into our own shape (so the UI is not coupled to Apple's field names), and it
 * lets us cache aggressively &mdash; the same few search terms get typed constantly
 * during a demo, and Apple rate-limits by IP at roughly 20 calls/minute.
 */
@Component
public class ITunesClient {

    private static final Logger log = LoggerFactory.getLogger(ITunesClient.class);

    private final RestClient restClient;
    private final AppProperties.Itunes config;

    public ITunesClient(RestClient itunesRestClient, AppProperties properties) {
        this.restClient = itunesRestClient;
        this.config = properties.itunes();
    }

    /**
     * @param term   free-text search term
     * @param entity iTunes entity name, e.g. {@code album}, {@code song}, {@code musicArtist}
     */
    @Cacheable(cacheNames = "itunesSearch", key = "#term.toLowerCase() + '|' + #entity + '|' + #limit + '|' + #offset")
    public List<ITunesResult> search(String term, String entity, int limit, int offset) {
        URI uri = UriComponentsBuilder.fromPath("/search")
                .queryParam("term", term)
                .queryParam("entity", entity)
                .queryParam("media", "music")
                .queryParam("country", config.country())
                .queryParam("limit", limit)
                .queryParam("offset", offset)
                .build()
                .encode()
                .toUri();

        return execute(uri, "search");
    }

    /** Re-hydrate a single catalog record by Apple's id (used when saving to the library). */
    @Cacheable(cacheNames = "itunesLookup", key = "#appleCatalogId")
    public ITunesResult lookup(long appleCatalogId) {
        URI uri = UriComponentsBuilder.fromPath("/lookup")
                .queryParam("id", appleCatalogId)
                .queryParam("country", config.country())
                .build()
                .encode()
                .toUri();

        List<ITunesResult> results = execute(uri, "lookup");
        return results.isEmpty() ? null : results.getFirst();
    }

    private List<ITunesResult> execute(URI uri, String operation) {
        try {
            ITunesResponse response = restClient.get()
                    .uri(uri)
                    /*
                     * iTunes replies with Content-Type: text/javascript, which Spring will
                     * not bind to a record unless we say we accept JSON and let the
                     * converter run anyway.
                     */
                    .accept(MediaType.APPLICATION_JSON, MediaType.valueOf("text/javascript"))
                    .retrieve()
                    .body(ITunesResponse.class);

            if (response == null || response.results() == null) {
                return List.of();
            }
            return response.results();

        } catch (ResourceAccessException ex) {
            log.warn("iTunes {} timed out or was unreachable: {}", operation, ex.getMessage());
            throw new ApiException.UpstreamUnavailable(
                    "The music catalog service is temporarily unreachable. Please try again.", ex);
        } catch (RestClientException ex) {
            log.warn("iTunes {} failed: {}", operation, ex.getMessage());
            throw new ApiException.UpstreamUnavailable(
                    "The music catalog service returned an unexpected response.", ex);
        }
    }
}
