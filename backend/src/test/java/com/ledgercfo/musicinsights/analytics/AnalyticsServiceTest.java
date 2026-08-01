package com.ledgercfo.musicinsights.analytics;

import com.ledgercfo.musicinsights.analytics.dto.AnalyticsDtos.AnalyticsResponse;
import com.ledgercfo.musicinsights.library.LibraryAlbum;
import com.ledgercfo.musicinsights.library.LibraryAlbumRepository;
import com.ledgercfo.musicinsights.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AnalyticsServiceTest {

    private static final Long USER_ID = 1L;

    @Mock
    private LibraryAlbumRepository repository;

    private AnalyticsService service;

    @BeforeEach
    void setUp() {
        service = new AnalyticsService(repository);
    }

    private LibraryAlbum album(String title, String artist, String genre, LocalDate release,
                               Integer trackCount, Short rating, Instant createdAt) {
        LibraryAlbum a = new LibraryAlbum(new User("u@e.com", "hash", "U"), 1L, title, artist);
        a.setGenre(genre);
        a.setReleaseDate(release);
        a.setTrackCount(trackCount);
        a.setUserRating(rating);
        // createdAt is set by JPA auditing in production, so it has to be injected here.
        ReflectionTestUtils.setField(a, "createdAt", createdAt);
        return a;
    }

    @Test
    @DisplayName("an empty library yields zeroed summary and empty series, not nulls")
    void emptyLibrary() {
        when(repository.findByUserIdOrderByCreatedAtDesc(anyLong())).thenReturn(List.of());
        when(repository.countByGenre(anyLong())).thenReturn(List.of());
        when(repository.countByArtist(anyLong())).thenReturn(List.of());
        when(repository.countByReleaseYear(anyLong())).thenReturn(List.of());

        AnalyticsResponse result = service.buildAnalytics(USER_ID);

        assertThat(result.summary().totalAlbums()).isZero();
        assertThat(result.summary().averageRating()).isNull();
        assertThat(result.libraryGrowth()).isEmpty();
        // The histogram and rating buckets still render so the charts keep a stable axis.
        assertThat(result.trackCountHistogram()).hasSize(6);
        assertThat(result.ratingDistribution()).hasSize(6);
        assertThat(result.ratingDistribution()).allMatch(r -> r.count() == 0);
    }

    @Test
    @DisplayName("summary counts distinct artists, genres, tracks and average rating")
    void summaryAggregates() {
        Instant now = Instant.now();
        when(repository.findByUserIdOrderByCreatedAtDesc(anyLong())).thenReturn(List.of(
                album("A", "Radiohead", "Alternative", LocalDate.of(1997, 5, 21), 12, (short) 5, now),
                album("B", "Radiohead", "Alternative", LocalDate.of(2000, 10, 2), 10, (short) 4, now),
                album("C", "Miles Davis", "Jazz", LocalDate.of(1959, 8, 17), 5, null, now)));
        when(repository.countByGenre(anyLong())).thenReturn(List.of());
        when(repository.countByArtist(anyLong())).thenReturn(List.of());
        when(repository.countByReleaseYear(anyLong())).thenReturn(List.of());

        var summary = service.buildAnalytics(USER_ID).summary();

        assertThat(summary.totalAlbums()).isEqualTo(3);
        assertThat(summary.distinctArtists()).isEqualTo(2);
        assertThat(summary.distinctGenres()).isEqualTo(2);
        assertThat(summary.totalTracks()).isEqualTo(27);
        assertThat(summary.ratedAlbums()).isEqualTo(2);
        assertThat(summary.averageRating()).isEqualTo(4.5);
        assertThat(summary.earliestReleaseYear()).isEqualTo(1959);
        assertThat(summary.latestReleaseYear()).isEqualTo(2000);
    }

    @Test
    @DisplayName("albums with no track count are excluded from the histogram, not bucketed as zero")
    void histogramIgnoresNullTrackCounts() {
        Instant now = Instant.now();
        when(repository.findByUserIdOrderByCreatedAtDesc(anyLong())).thenReturn(List.of(
                album("A", "X", "Rock", null, 2, null, now),      // 1-3
                album("B", "X", "Rock", null, 12, null, now),     // 10-14
                album("C", "X", "Rock", null, 30, null, now),     // 21+
                album("D", "X", "Rock", null, null, null, now))); // excluded
        when(repository.countByGenre(anyLong())).thenReturn(List.of());
        when(repository.countByArtist(anyLong())).thenReturn(List.of());
        when(repository.countByReleaseYear(anyLong())).thenReturn(List.of());

        var histogram = service.buildAnalytics(USER_ID).trackCountHistogram();

        assertThat(histogram).extracting("label", "count")
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("1-3", 1L),
                        org.assertj.core.groups.Tuple.tuple("4-6", 0L),
                        org.assertj.core.groups.Tuple.tuple("7-9", 0L),
                        org.assertj.core.groups.Tuple.tuple("10-14", 1L),
                        org.assertj.core.groups.Tuple.tuple("15-20", 0L),
                        org.assertj.core.groups.Tuple.tuple("21+", 1L));

        long total = histogram.stream().mapToLong(b -> b.count()).sum();
        assertThat(total).isEqualTo(3);
    }

    @Test
    @DisplayName("growth curve fills empty months so the line does not fake a steady climb")
    void growthCurveFillsGaps() {
        Instant threeMonthsAgo = Instant.now().minus(70, ChronoUnit.DAYS);
        Instant now = Instant.now();

        when(repository.findByUserIdOrderByCreatedAtDesc(anyLong())).thenReturn(List.of(
                album("A", "X", "Rock", null, 10, null, threeMonthsAgo),
                album("B", "X", "Rock", null, 10, null, now)));
        when(repository.countByGenre(anyLong())).thenReturn(List.of());
        when(repository.countByArtist(anyLong())).thenReturn(List.of());
        when(repository.countByReleaseYear(anyLong())).thenReturn(List.of());

        var growth = service.buildAnalytics(USER_ID).libraryGrowth();

        assertThat(growth).hasSizeGreaterThanOrEqualTo(3);
        assertThat(growth.getFirst().cumulative()).isEqualTo(1);
        assertThat(growth.getLast().cumulative()).isEqualTo(2);
        // Cumulative must never decrease.
        for (int i = 1; i < growth.size(); i++) {
            assertThat(growth.get(i).cumulative())
                    .isGreaterThanOrEqualTo(growth.get(i - 1).cumulative());
        }
    }

    @Test
    @DisplayName("rating distribution always emits all five stars plus Unrated")
    void ratingDistributionIsStable() {
        Instant now = Instant.now();
        when(repository.findByUserIdOrderByCreatedAtDesc(anyLong())).thenReturn(List.of(
                album("A", "X", "Rock", null, 10, (short) 5, now),
                album("B", "X", "Rock", null, 10, (short) 5, now),
                album("C", "X", "Rock", null, 10, null, now)));
        when(repository.countByGenre(anyLong())).thenReturn(List.of());
        when(repository.countByArtist(anyLong())).thenReturn(List.of());
        when(repository.countByReleaseYear(anyLong())).thenReturn(List.of());

        var ratings = service.buildAnalytics(USER_ID).ratingDistribution();

        assertThat(ratings).hasSize(6);
        assertThat(ratings).extracting("label")
                .containsExactly("1★", "2★", "3★", "4★", "5★", "Unrated");
        assertThat(ratings.get(4).count()).isEqualTo(2);
        assertThat(ratings.get(5).count()).isEqualTo(1);
    }
}
