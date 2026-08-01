package com.ledgercfo.musicinsights.search;

import com.ledgercfo.musicinsights.search.dto.SearchDtos.CatalogItem;
import com.ledgercfo.musicinsights.search.dto.SearchDtos.ITunesResult;
import org.springframework.stereotype.Component;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Set;

/**
 * Translates Apple's response records into our own {@link CatalogItem} shape.
 *
 * <p>Kept separate from {@link ITunesClient} so the mapping rules &mdash; which are the
 * fiddly part &mdash; can be unit-tested without any HTTP.
 */
@Component
public class CatalogMapper {

    /**
     * Albums carry {@code collectionId}; songs and artists do not, so we fall back
     * through the other identifier fields rather than dropping the result.
     */
    public CatalogItem toCatalogItem(ITunesResult result, Set<Long> savedCatalogIds) {
        Long catalogId = firstNonNull(result.collectionId(), result.trackId(), result.artistId());

        String title = result.collectionName() != null
                ? result.collectionName()
                : (result.trackName() != null ? result.trackName() : result.artistName());

        return new CatalogItem(
                catalogId,
                title,
                result.artistName(),
                result.primaryGenreName(),
                parseReleaseDate(result.releaseDate()),
                result.trackCount(),
                result.trackTimeMillis(),
                result.collectionPrice() != null ? result.collectionPrice() : result.trackPrice(),
                upscaleArtwork(result.artworkUrl100()),
                result.collectionViewUrl() != null
                        ? result.collectionViewUrl()
                        : result.trackViewUrl(),
                catalogId != null && savedCatalogIds.contains(catalogId));
    }

    /**
     * Apple returns ISO-8601 instants ({@code 2000-07-10T07:00:00Z}); we only care about
     * the calendar date. A malformed or absent value degrades to {@code null} rather than
     * failing the whole search &mdash; one odd record should not break the page.
     */
    public static LocalDate parseReleaseDate(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return OffsetDateTime.parse(raw).toLocalDate();
        } catch (DateTimeException ex) {
            try {
                return LocalDate.parse(raw.substring(0, Math.min(10, raw.length())));
            } catch (DateTimeException | IndexOutOfBoundsException ignored) {
                return null;
            }
        }
    }

    /**
     * The catalog only ever returns a 100x100 thumbnail URL, which looks poor on a
     * retina grid. The path segment is a documented resize token, so swapping it gives a
     * sharp image at no extra cost.
     */
    public static String upscaleArtwork(String artworkUrl100) {
        if (artworkUrl100 == null) {
            return null;
        }
        return artworkUrl100.replace("100x100bb", "400x400bb");
    }

    @SafeVarargs
    private static <T> T firstNonNull(T... values) {
        for (T value : values) {
            if (value != null) {
                return value;
            }
        }
        return null;
    }
}
