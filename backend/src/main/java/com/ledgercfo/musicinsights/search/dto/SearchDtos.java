package com.ledgercfo.musicinsights.search.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Payloads for the iTunes catalog proxy. */
public final class SearchDtos {

    private SearchDtos() {
    }

    /**
     * Raw iTunes response. Annotated to ignore unknown properties because Apple returns
     * a wide, undocumented and changing field set &mdash; we bind only what we use.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ITunesResponse(int resultCount, List<ITunesResult> results) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ITunesResult(
            Long collectionId,
            Long trackId,
            Long artistId,
            String collectionName,
            String trackName,
            String artistName,
            String primaryGenreName,
            String releaseDate,
            Integer trackCount,
            Long trackTimeMillis,
            BigDecimal collectionPrice,
            BigDecimal trackPrice,
            String artworkUrl100,
            String collectionViewUrl,
            String trackViewUrl,
            String country,
            String collectionExplicitness) {
    }

    /**
     * What the frontend actually consumes: one normalised shape regardless of which
     * iTunes entity was queried, with the fields that map onto our library schema.
     */
    public record CatalogItem(
            Long appleCatalogId,
            String title,
            String artistName,
            String genre,
            LocalDate releaseDate,
            Integer trackCount,
            Long durationMillis,
            BigDecimal price,
            String artworkUrl,
            String viewUrl,
            /* True when this album is already in the caller's library, so the UI can
             * render "Saved" instead of an add button without a second round trip. */
            boolean savedInLibrary) {
    }

    public record SearchResponse(
            String query,
            String type,
            int count,
            int limit,
            int offset,
            List<CatalogItem> results) {
    }
}
