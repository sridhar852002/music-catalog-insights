package com.ledgercfo.musicinsights.search;

import com.ledgercfo.musicinsights.common.ApiException;
import com.ledgercfo.musicinsights.library.LibraryAlbum;
import com.ledgercfo.musicinsights.library.LibraryAlbumRepository;
import com.ledgercfo.musicinsights.search.dto.SearchDtos.CatalogItem;
import com.ledgercfo.musicinsights.search.dto.SearchDtos.ITunesResult;
import com.ledgercfo.musicinsights.search.dto.SearchDtos.SearchResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class SearchService {

    /**
     * The API exposes friendly type names; Apple expects its own entity vocabulary.
     * Mapping here keeps Apple's naming out of our public contract.
     */
    private static final Map<String, String> SUPPORTED_TYPES = Map.of(
            "album", "album",
            "song", "song",
            "artist", "musicArtist");

    private final ITunesClient iTunesClient;
    private final CatalogMapper catalogMapper;
    private final LibraryAlbumRepository libraryRepository;

    public SearchService(ITunesClient iTunesClient, CatalogMapper catalogMapper,
                         LibraryAlbumRepository libraryRepository) {
        this.iTunesClient = iTunesClient;
        this.catalogMapper = catalogMapper;
        this.libraryRepository = libraryRepository;
    }

    @Transactional(readOnly = true)
    public SearchResponse search(Long userId, String query, String type, int limit, int offset) {
        String normalisedType = normaliseType(type);
        String entity = SUPPORTED_TYPES.get(normalisedType);

        List<ITunesResult> raw = iTunesClient.search(query.trim(), entity, limit, offset);

        /*
         * One query for the whole page rather than an exists-check per result: the page
         * is at most `limit` rows, and this keeps the endpoint at two round trips total
         * regardless of page size.
         */
        Set<Long> savedIds = libraryRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(LibraryAlbum::getAppleCatalogId)
                .collect(Collectors.toSet());

        List<CatalogItem> items = raw.stream()
                .map(r -> catalogMapper.toCatalogItem(r, savedIds))
                // Apple occasionally returns records with no usable identifier; they
                // could never be saved, so they are dropped rather than shown.
                .filter(item -> item.appleCatalogId() != null && item.title() != null)
                .toList();

        return new SearchResponse(query, normalisedType, items.size(), limit, offset, items);
    }

    private String normaliseType(String type) {
        String normalised = (type == null || type.isBlank())
                ? "album"
                : type.trim().toLowerCase(Locale.ROOT);

        if (!SUPPORTED_TYPES.containsKey(normalised)) {
            throw new ApiException.BadRequest(
                    "Unsupported search type '" + type + "'. Supported types: album, song, artist");
        }
        return normalised;
    }
}
