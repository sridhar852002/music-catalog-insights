package com.ledgercfo.musicinsights.library;

import com.ledgercfo.musicinsights.common.ApiException;
import com.ledgercfo.musicinsights.library.dto.LibraryDtos.CreateLibraryAlbumRequest;
import com.ledgercfo.musicinsights.library.dto.LibraryDtos.LibraryAlbumResponse;
import com.ledgercfo.musicinsights.library.dto.LibraryDtos.UpdateLibraryAlbumRequest;
import com.ledgercfo.musicinsights.search.CatalogMapper;
import com.ledgercfo.musicinsights.search.ITunesClient;
import com.ledgercfo.musicinsights.search.dto.SearchDtos.ITunesResult;
import com.ledgercfo.musicinsights.user.User;
import com.ledgercfo.musicinsights.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

@Service
public class LibraryService {

    private static final Logger log = LoggerFactory.getLogger(LibraryService.class);

    /** Sort keys the client may use, mapped to entity properties. */
    public static final Set<String> SORTABLE_FIELDS =
            Set.of("createdAt", "updatedAt", "title", "artistName", "genre", "releaseDate",
                    "trackCount", "userRating");

    private final LibraryAlbumRepository repository;
    private final UserRepository userRepository;
    private final LibraryMapper mapper;
    private final ITunesClient iTunesClient;

    public LibraryService(LibraryAlbumRepository repository, UserRepository userRepository,
                          LibraryMapper mapper, ITunesClient iTunesClient) {
        this.repository = repository;
        this.userRepository = userRepository;
        this.mapper = mapper;
        this.iTunesClient = iTunesClient;
    }

    @Transactional(readOnly = true)
    public Page<LibraryAlbumResponse> list(Long userId, Pageable pageable) {
        return repository.findByUserId(userId, pageable).map(mapper::toResponse);
    }

    @Transactional(readOnly = true)
    public LibraryAlbumResponse get(Long userId, Long id) {
        return mapper.toResponse(findOwned(userId, id));
    }

    @Transactional
    public LibraryAlbumResponse create(Long userId, CreateLibraryAlbumRequest request) {
        if (repository.existsByUserIdAndAppleCatalogId(userId, request.appleCatalogId())) {
            throw new ApiException.Conflict("This album is already in your library");
        }

        User user = userRepository.getReferenceById(userId);

        /*
         * Trust but verify: the client normally posts the snapshot it got from our own
         * search response, but a caller could post only an appleCatalogId. In that case
         * (or when the title/artist are missing) we resolve the record from Apple so the
         * library row is never half-populated.
         */
        CreateLibraryAlbumRequest resolved = needsLookup(request)
                ? enrichFromCatalog(request)
                : request;

        if (isBlank(resolved.title()) || isBlank(resolved.artistName())) {
            throw new ApiException.BadRequest(
                    "Could not resolve album " + request.appleCatalogId()
                            + " in the catalog. Provide title and artistName explicitly.");
        }

        LibraryAlbum album = new LibraryAlbum(
                user, resolved.appleCatalogId(), resolved.title().trim(),
                resolved.artistName().trim());

        album.setGenre(trimToNull(resolved.genre()));
        album.setReleaseDate(resolved.releaseDate());
        album.setTrackCount(resolved.trackCount());
        album.setCollectionPrice(resolved.collectionPrice());
        album.setArtworkUrl(trimToNull(resolved.artworkUrl()));
        album.setUserRating(resolved.userRating());
        album.setUserNotes(trimToNull(resolved.userNotes()));

        return mapper.toResponse(repository.save(album));
    }

    @Transactional
    public LibraryAlbumResponse update(Long userId, Long id, UpdateLibraryAlbumRequest request) {
        LibraryAlbum album = findOwned(userId, id);

        // PUT semantics: the payload is the new state of the user-owned fields, so a
        // field omitted from the body clears it rather than being left untouched.
        album.setUserRating(request.userRating());
        album.setUserNotes(trimToNull(request.userNotes()));

        return mapper.toResponse(repository.save(album));
    }

    @Transactional
    public void delete(Long userId, Long id) {
        repository.delete(findOwned(userId, id));
    }

    /**
     * Always looks the row up by (id, userId) together. A row belonging to someone else
     * is reported as 404, not 403, so the endpoint does not reveal that the id exists.
     */
    private LibraryAlbum findOwned(Long userId, Long id) {
        return repository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ApiException.NotFound(
                        "Library album " + id + " was not found"));
    }

    private boolean needsLookup(CreateLibraryAlbumRequest request) {
        return isBlank(request.title()) || isBlank(request.artistName());
    }

    private CreateLibraryAlbumRequest enrichFromCatalog(CreateLibraryAlbumRequest request) {
        ITunesResult result;
        try {
            result = iTunesClient.lookup(request.appleCatalogId());
        } catch (ApiException.UpstreamUnavailable ex) {
            // The user's intent is clear and we may still have enough from the request;
            // fail only if the mandatory fields are genuinely missing (checked by caller).
            log.warn("Catalog lookup for {} failed while saving: {}",
                    request.appleCatalogId(), ex.getMessage());
            return request;
        }

        if (result == null) {
            return request;
        }

        return new CreateLibraryAlbumRequest(
                request.appleCatalogId(),
                firstNonBlank(request.title(), result.collectionName(), result.trackName()),
                firstNonBlank(request.artistName(), result.artistName()),
                firstNonBlank(request.genre(), result.primaryGenreName()),
                request.releaseDate() != null
                        ? request.releaseDate()
                        : CatalogMapper.parseReleaseDate(result.releaseDate()),
                request.trackCount() != null ? request.trackCount() : result.trackCount(),
                request.collectionPrice() != null
                        ? request.collectionPrice()
                        : result.collectionPrice(),
                firstNonBlank(request.artworkUrl(),
                        CatalogMapper.upscaleArtwork(result.artworkUrl100())),
                request.userRating(),
                request.userNotes());
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (!isBlank(value)) {
                return value;
            }
        }
        return null;
    }
}
