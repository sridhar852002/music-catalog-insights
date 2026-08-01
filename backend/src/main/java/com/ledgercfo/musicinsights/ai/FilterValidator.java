package com.ledgercfo.musicinsights.ai;

import com.ledgercfo.musicinsights.ai.dto.AiDtos.LibraryQueryFilter;
import org.springframework.stereotype.Component;

import java.time.Year;
import java.util.List;
import java.util.Set;

/**
 * Clamps a model-produced query plan into a shape the persistence layer will accept.
 *
 * <p>Treating the LLM as an untrusted input source is the whole point: it is prompted to
 * stay inside these bounds, but nothing depends on it having complied. Out-of-range
 * numbers are clamped, swapped ranges are corrected, unknown sort keys are replaced with
 * a safe default, and over-long strings are truncated. The result is always a filter that
 * runs &mdash; a bad plan degrades into a broad answer rather than an error page.
 */
@Component
public class FilterValidator {

    /** Sort keys the planner may choose. Anything else falls back to {@code createdAt}. */
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "createdAt", "updatedAt", "title", "artistName", "genre", "releaseDate",
            "trackCount", "userRating");

    private static final String DEFAULT_SORT = "createdAt";
    private static final int MAX_TERM_LENGTH = 200;
    private static final int MAX_GENRES = 10;
    private static final int DEFAULT_LIMIT = 50;
    private static final int MAX_LIMIT = 200;
    private static final int MIN_YEAR = 1900;

    public LibraryQueryFilter sanitize(LibraryQueryFilter raw) {
        if (raw == null) {
            return LibraryQueryFilter.empty();
        }

        Integer fromYear = clampYear(raw.releasedFromYear());
        Integer toYear = clampYear(raw.releasedToYear());
        // A model that says "between 2010 and 2005" meant a range; honour the intent.
        if (fromYear != null && toYear != null && fromYear > toYear) {
            Integer swap = fromYear;
            fromYear = toYear;
            toYear = swap;
        }

        Integer minTracks = clampNonNegative(raw.minTrackCount(), 10_000);
        Integer maxTracks = clampNonNegative(raw.maxTrackCount(), 10_000);
        if (minTracks != null && maxTracks != null && minTracks > maxTracks) {
            Integer swap = minTracks;
            minTracks = maxTracks;
            maxTracks = swap;
        }

        Integer minRating = clampRange(raw.minRating(), 1, 5);
        Integer maxRating = clampRange(raw.maxRating(), 1, 5);
        if (minRating != null && maxRating != null && minRating > maxRating) {
            Integer swap = minRating;
            minRating = maxRating;
            maxRating = swap;
        }

        List<String> genres = raw.genres() == null ? null : raw.genres().stream()
                .filter(g -> g != null && !g.isBlank())
                .map(FilterValidator::truncate)
                .distinct()
                .limit(MAX_GENRES)
                .toList();

        String sortBy = raw.sortBy() != null && ALLOWED_SORT_FIELDS.contains(raw.sortBy())
                ? raw.sortBy()
                : DEFAULT_SORT;

        String sortDirection = "asc".equalsIgnoreCase(raw.sortDirection()) ? "asc" : "desc";

        int limit = raw.limit() == null || raw.limit() <= 0
                ? DEFAULT_LIMIT
                : Math.min(raw.limit(), MAX_LIMIT);

        return new LibraryQueryFilter(
                truncate(raw.titleContains()),
                truncate(raw.artistContains()),
                genres == null || genres.isEmpty() ? null : genres,
                fromYear,
                toYear,
                minTracks,
                maxTracks,
                minRating,
                maxRating,
                raw.unratedOnly(),
                truncate(raw.notesContains()),
                sortBy,
                sortDirection,
                limit);
    }

    /** Human-readable restatement of what actually ran, shown next to the answer. */
    public String describe(LibraryQueryFilter filter) {
        StringBuilder sb = new StringBuilder("Showing albums");
        List<String> clauses = new java.util.ArrayList<>();

        if (filter.titleContains() != null) {
            clauses.add("with a title containing \"" + filter.titleContains() + "\"");
        }
        if (filter.artistContains() != null) {
            clauses.add("by artists matching \"" + filter.artistContains() + "\"");
        }
        if (filter.genres() != null && !filter.genres().isEmpty()) {
            clauses.add("in genre " + String.join(" or ", filter.genres()));
        }
        if (filter.releasedFromYear() != null && filter.releasedToYear() != null) {
            clauses.add("released between " + filter.releasedFromYear()
                    + " and " + filter.releasedToYear());
        } else if (filter.releasedFromYear() != null) {
            clauses.add("released in or after " + filter.releasedFromYear());
        } else if (filter.releasedToYear() != null) {
            clauses.add("released in or before " + filter.releasedToYear());
        }
        if (filter.minTrackCount() != null && filter.maxTrackCount() != null) {
            clauses.add("with " + filter.minTrackCount() + "-"
                    + filter.maxTrackCount() + " tracks");
        } else if (filter.minTrackCount() != null) {
            clauses.add("with at least " + filter.minTrackCount() + " tracks");
        } else if (filter.maxTrackCount() != null) {
            clauses.add("with at most " + filter.maxTrackCount() + " tracks");
        }
        if (Boolean.TRUE.equals(filter.unratedOnly())) {
            clauses.add("that you have not rated");
        } else if (filter.minRating() != null && filter.maxRating() != null) {
            clauses.add("rated " + filter.minRating() + "-" + filter.maxRating() + " stars");
        } else if (filter.minRating() != null) {
            clauses.add("rated at least " + filter.minRating() + " stars");
        } else if (filter.maxRating() != null) {
            clauses.add("rated at most " + filter.maxRating() + " stars");
        }
        if (filter.notesContains() != null) {
            clauses.add("with notes mentioning \"" + filter.notesContains() + "\"");
        }

        if (clauses.isEmpty()) {
            sb.append(" from your whole library");
        } else {
            sb.append(' ').append(String.join(", ", clauses));
        }

        sb.append(", sorted by ").append(humanSortField(filter.sortBy())).append(' ')
                .append("asc".equals(filter.sortDirection()) ? "ascending" : "descending")
                .append('.');

        return sb.toString();
    }

    private static String humanSortField(String sortBy) {
        return switch (sortBy == null ? DEFAULT_SORT : sortBy) {
            case "createdAt" -> "date added";
            case "updatedAt" -> "date updated";
            case "title" -> "title";
            case "artistName" -> "artist";
            case "genre" -> "genre";
            case "releaseDate" -> "release date";
            case "trackCount" -> "track count";
            case "userRating" -> "your rating";
            default -> sortBy;
        };
    }

    private static Integer clampYear(Integer year) {
        if (year == null) {
            return null;
        }
        int maxYear = Year.now().getValue() + 1;
        return Math.clamp(year, MIN_YEAR, maxYear);
    }

    private static Integer clampNonNegative(Integer value, int max) {
        if (value == null) {
            return null;
        }
        return Math.clamp(value, 0, max);
    }

    private static Integer clampRange(Integer value, int min, int max) {
        if (value == null) {
            return null;
        }
        return Math.clamp(value, min, max);
    }

    private static String truncate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() <= MAX_TERM_LENGTH
                ? trimmed
                : trimmed.substring(0, MAX_TERM_LENGTH);
    }
}
