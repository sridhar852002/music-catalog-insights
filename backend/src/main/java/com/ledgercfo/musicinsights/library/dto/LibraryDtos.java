package com.ledgercfo.musicinsights.library.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Request/response payloads for {@code /api/library}. */
public final class LibraryDtos {

    private LibraryDtos() {
    }

    /**
     * Save an album. The client sends the catalog snapshot it already has from the search
     * results; the server re-validates it and, when {@code title}/{@code artistName} are
     * missing, back-fills from an iTunes lookup by {@code appleCatalogId}.
     */
    public record CreateLibraryAlbumRequest(
            @NotNull(message = "appleCatalogId is required")
            @Positive(message = "must be a positive Apple catalog id")
            Long appleCatalogId,

            @Size(max = 500, message = "must be at most 500 characters")
            String title,

            @Size(max = 500, message = "must be at most 500 characters")
            String artistName,

            @Size(max = 120, message = "must be at most 120 characters")
            String genre,

            /*
             * Deliberately unconstrained in time: Apple's catalog lists announced albums
             * with future release dates, and rejecting those would make perfectly valid
             * search results unsavable.
             */
            LocalDate releaseDate,

            @Min(value = 0, message = "cannot be negative")
            @Max(value = 10_000, message = "is implausibly large")
            Integer trackCount,

            @jakarta.validation.constraints.DecimalMin(value = "0.0", message = "cannot be negative")
            BigDecimal collectionPrice,

            @Size(max = 1000, message = "must be at most 1000 characters")
            String artworkUrl,

            @Min(value = 1, message = "must be between 1 and 5")
            @Max(value = 5, message = "must be between 1 and 5")
            Short userRating,

            @Size(max = 2000, message = "must be at most 2000 characters")
            String userNotes) {
    }

    /**
     * Update the user-owned fields of a saved album.
     *
     * <p>Catalog fields are intentionally not updatable: they are Apple's data, and
     * letting the client rewrite them would make the analytics meaningless. Both fields
     * are nullable so a rating or note can be cleared.
     */
    public record UpdateLibraryAlbumRequest(
            @Min(value = 1, message = "must be between 1 and 5")
            @Max(value = 5, message = "must be between 1 and 5")
            Short userRating,

            @Size(max = 2000, message = "must be at most 2000 characters")
            String userNotes) {
    }

    public record LibraryAlbumResponse(
            Long id,
            Long appleCatalogId,
            String title,
            String artistName,
            String genre,
            LocalDate releaseDate,
            Integer trackCount,
            BigDecimal collectionPrice,
            String artworkUrl,
            Short userRating,
            String userNotes,
            Instant createdAt,
            Instant updatedAt) {
    }

    /** Envelope for paged library reads. */
    public record PagedResponse<T>(
            List<T> content,
            int page,
            int size,
            long totalElements,
            int totalPages,
            boolean first,
            boolean last) {

        public static <T> PagedResponse<T> from(org.springframework.data.domain.Page<T> page) {
            return new PagedResponse<>(
                    page.getContent(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages(),
                    page.isFirst(),
                    page.isLast());
        }
    }
}
