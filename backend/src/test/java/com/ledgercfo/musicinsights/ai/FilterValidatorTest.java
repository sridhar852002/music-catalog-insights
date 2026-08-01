package com.ledgercfo.musicinsights.ai;

import com.ledgercfo.musicinsights.ai.dto.AiDtos.LibraryQueryFilter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The validator is what lets the rest of the code treat the LLM's output as ordinary
 * data. Each case here is a plausible way a model gets it wrong.
 */
class FilterValidatorTest {

    private final FilterValidator validator = new FilterValidator();

    private static LibraryQueryFilter filter(Integer minRating, Integer maxRating,
                                             Integer fromYear, Integer toYear,
                                             String sortBy, Integer limit) {
        return new LibraryQueryFilter(null, null, null, fromYear, toYear, null, null,
                minRating, maxRating, null, null, sortBy, null, limit);
    }

    @Test
    @DisplayName("null filter becomes a safe empty filter")
    void nullFilterIsSafe() {
        LibraryQueryFilter result = validator.sanitize(null);
        assertThat(result).isNotNull();
        assertThat(result.limit()).isNull();
    }

    @Test
    @DisplayName("out-of-range ratings are clamped to 1-5")
    void clampsRatings() {
        LibraryQueryFilter result = validator.sanitize(filter(0, 99, null, null, null, null));
        assertThat(result.minRating()).isEqualTo(1);
        assertThat(result.maxRating()).isEqualTo(5);
    }

    @Test
    @DisplayName("a reversed year range is corrected rather than rejected")
    void swapsReversedYearRange() {
        LibraryQueryFilter result = validator.sanitize(filter(null, null, 2010, 2005, null, null));
        assertThat(result.releasedFromYear()).isEqualTo(2005);
        assertThat(result.releasedToYear()).isEqualTo(2010);
    }

    @Test
    @DisplayName("a reversed rating range is corrected")
    void swapsReversedRatingRange() {
        LibraryQueryFilter result = validator.sanitize(filter(5, 2, null, null, null, null));
        assertThat(result.minRating()).isEqualTo(2);
        assertThat(result.maxRating()).isEqualTo(5);
    }

    @Test
    @DisplayName("implausible years are clamped into range")
    void clampsYears() {
        LibraryQueryFilter result = validator.sanitize(filter(null, null, 1200, 9999, null, null));
        assertThat(result.releasedFromYear()).isEqualTo(1900);
        assertThat(result.releasedToYear())
                .isEqualTo(java.time.Year.now().getValue() + 1);
    }

    @Test
    @DisplayName("an unknown sort key falls back to createdAt instead of reaching JPA")
    void rejectsUnknownSortKey() {
        assertThat(validator.sanitize(filter(null, null, null, null, "'; DROP TABLE users --", null))
                .sortBy()).isEqualTo("createdAt");
        assertThat(validator.sanitize(filter(null, null, null, null, "passwordHash", null))
                .sortBy()).isEqualTo("createdAt");
    }

    @Test
    @DisplayName("a known sort key is preserved")
    void preservesKnownSortKey() {
        assertThat(validator.sanitize(filter(null, null, null, null, "releaseDate", null))
                .sortBy()).isEqualTo("releaseDate");
    }

    @Test
    @DisplayName("limit is defaulted and capped")
    void clampsLimit() {
        assertThat(validator.sanitize(filter(null, null, null, null, null, null)).limit())
                .isEqualTo(50);
        assertThat(validator.sanitize(filter(null, null, null, null, null, 100_000)).limit())
                .isEqualTo(200);
        assertThat(validator.sanitize(filter(null, null, null, null, null, -5)).limit())
                .isEqualTo(50);
    }

    @Test
    @DisplayName("blank and duplicate genres are dropped, and the list is capped")
    void cleansGenres() {
        List<String> messy = new java.util.ArrayList<>(List.of("Rock", "  ", "Rock", "Jazz"));
        messy.addAll(IntStream.range(0, 20).mapToObj(i -> "Genre" + i).toList());

        LibraryQueryFilter result = validator.sanitize(new LibraryQueryFilter(
                null, null, messy, null, null, null, null, null, null, null, null,
                null, null, null));

        assertThat(result.genres()).hasSize(10);
        assertThat(result.genres()).startsWith("Rock", "Jazz");
    }

    @Test
    @DisplayName("over-long search terms are truncated")
    void truncatesLongTerms() {
        char[] longTerm = new char[500];
        Arrays.fill(longTerm, 'a');

        LibraryQueryFilter result = validator.sanitize(new LibraryQueryFilter(
                new String(longTerm), null, null, null, null, null, null, null, null,
                null, null, null, null, null));

        assertThat(result.titleContains()).hasSize(200);
    }

    @Test
    @DisplayName("describe() restates the filter in plain English")
    void describesFilter() {
        LibraryQueryFilter f = validator.sanitize(new LibraryQueryFilter(
                null, null, List.of("Jazz"), 1950, 1959, null, null, 4, null, null, null,
                "releaseDate", "asc", null));

        String description = validator.describe(f);
        assertThat(description)
                .contains("Jazz")
                .contains("between 1950 and 1959")
                .contains("at least 4 stars")
                .contains("release date ascending");
    }

    @Test
    @DisplayName("describe() says so when nothing is constrained")
    void describesEmptyFilter() {
        assertThat(validator.describe(validator.sanitize(LibraryQueryFilter.empty())))
                .contains("your whole library");
    }
}
