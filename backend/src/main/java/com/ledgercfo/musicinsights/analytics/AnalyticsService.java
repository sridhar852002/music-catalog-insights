package com.ledgercfo.musicinsights.analytics;

import com.ledgercfo.musicinsights.analytics.dto.AnalyticsDtos.AnalyticsResponse;
import com.ledgercfo.musicinsights.analytics.dto.AnalyticsDtos.GrowthPoint;
import com.ledgercfo.musicinsights.analytics.dto.AnalyticsDtos.HistogramBucket;
import com.ledgercfo.musicinsights.analytics.dto.AnalyticsDtos.LabelledCount;
import com.ledgercfo.musicinsights.analytics.dto.AnalyticsDtos.Summary;
import com.ledgercfo.musicinsights.analytics.dto.AnalyticsDtos.YearCount;
import com.ledgercfo.musicinsights.library.LibraryAlbum;
import com.ledgercfo.musicinsights.library.LibraryAlbumRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.stream.Collectors;

@Service
public class AnalyticsService {

    private static final int TOP_ARTISTS_LIMIT = 10;

    /**
     * Histogram edges for album length. Chosen around how albums actually cluster &mdash;
     * singles and EPs at the bottom, the 10-14 track "standard album" in the middle, and
     * an open-ended tail for compilations and box sets.
     */
    private static final int[] TRACK_BUCKET_LOWER_BOUNDS = {1, 4, 7, 10, 15, 21};

    private final LibraryAlbumRepository repository;

    public AnalyticsService(LibraryAlbumRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public AnalyticsResponse buildAnalytics(Long userId) {
        /*
         * Genre / artist / year aggregate in SQL (they are pure GROUP BY and stay cheap
         * as the table grows). The histogram, growth curve and rating spread need bucket
         * logic that is clearer in Java, so those read the rows once and fold in memory.
         * A personal library is a few hundred rows at most, so the single fetch is fine.
         */
        List<LibraryAlbum> albums = repository.findByUserIdOrderByCreatedAtDesc(userId);

        List<LabelledCount> byGenre = repository.countByGenre(userId).stream()
                .map(row -> new LabelledCount(row.getKey(), row.getCount()))
                .toList();

        List<LabelledCount> topArtists = repository.countByArtist(userId).stream()
                .limit(TOP_ARTISTS_LIMIT)
                .map(row -> new LabelledCount(row.getKey(), row.getCount()))
                .toList();

        List<YearCount> releasesByYear = repository.countByReleaseYear(userId).stream()
                .filter(row -> row.getYear() != null)
                .map(row -> new YearCount(row.getYear(), row.getCount()))
                .toList();

        return new AnalyticsResponse(
                buildSummary(albums),
                byGenre,
                topArtists,
                releasesByYear,
                buildTrackHistogram(albums),
                buildGrowthCurve(albums),
                buildRatingDistribution(albums));
    }

    private Summary buildSummary(List<LibraryAlbum> albums) {
        if (albums.isEmpty()) {
            return new Summary(0, 0, 0, 0, null, 0, null, null);
        }

        long distinctArtists = albums.stream()
                .map(LibraryAlbum::getArtistName)
                .filter(Objects::nonNull)
                .distinct()
                .count();

        long distinctGenres = albums.stream()
                .map(LibraryAlbum::getGenre)
                .filter(Objects::nonNull)
                .distinct()
                .count();

        long totalTracks = albums.stream()
                .map(LibraryAlbum::getTrackCount)
                .filter(Objects::nonNull)
                .mapToLong(Integer::longValue)
                .sum();

        List<Short> ratings = albums.stream()
                .map(LibraryAlbum::getUserRating)
                .filter(Objects::nonNull)
                .toList();

        // Null, not 0, when nothing is rated: an average of zero would read as "everyone
        // hates this library" on the dashboard tile.
        Double averageRating = ratings.isEmpty()
                ? null
                : Math.round(ratings.stream().mapToInt(Short::intValue).average().orElse(0) * 10.0)
                        / 10.0;

        var releaseYears = albums.stream()
                .map(LibraryAlbum::getReleaseDate)
                .filter(Objects::nonNull)
                .mapToInt(LocalDate::getYear);
        var yearStats = releaseYears.summaryStatistics();

        return new Summary(
                albums.size(),
                distinctArtists,
                distinctGenres,
                totalTracks,
                averageRating,
                ratings.size(),
                yearStats.getCount() == 0 ? null : yearStats.getMin(),
                yearStats.getCount() == 0 ? null : yearStats.getMax());
    }

    private List<HistogramBucket> buildTrackHistogram(List<LibraryAlbum> albums) {
        List<HistogramBucket> buckets = new ArrayList<>();

        for (int i = 0; i < TRACK_BUCKET_LOWER_BOUNDS.length; i++) {
            int lower = TRACK_BUCKET_LOWER_BOUNDS[i];
            boolean isLast = i == TRACK_BUCKET_LOWER_BOUNDS.length - 1;
            Integer upper = isLast ? null : TRACK_BUCKET_LOWER_BOUNDS[i + 1] - 1;

            long count = albums.stream()
                    .map(LibraryAlbum::getTrackCount)
                    .filter(Objects::nonNull)
                    .filter(tc -> tc >= lower && (upper == null || tc <= upper))
                    .count();

            String label = isLast ? lower + "+" : lower + "-" + upper;
            buckets.add(new HistogramBucket(label, lower, upper, count));
        }

        return buckets;
    }

    /**
     * Library size over time. Every month between the first save and the current month is
     * emitted, including empty ones, so the line chart shows real plateaus instead of
     * joining distant points into a misleading straight climb.
     */
    private List<GrowthPoint> buildGrowthCurve(List<LibraryAlbum> albums) {
        if (albums.isEmpty()) {
            return List.of();
        }

        TreeMap<YearMonth, Long> addedPerMonth = albums.stream()
                .filter(a -> a.getCreatedAt() != null)
                .collect(Collectors.groupingBy(
                        a -> YearMonth.from(a.getCreatedAt().atZone(ZoneOffset.UTC)),
                        TreeMap::new,
                        Collectors.counting()));

        if (addedPerMonth.isEmpty()) {
            return List.of();
        }

        YearMonth cursor = addedPerMonth.firstKey();
        YearMonth end = YearMonth.now(ZoneOffset.UTC);
        if (end.isBefore(cursor)) {
            end = cursor;
        }

        List<GrowthPoint> points = new ArrayList<>();
        long cumulative = 0;
        while (!cursor.isAfter(end)) {
            long added = addedPerMonth.getOrDefault(cursor, 0L);
            cumulative += added;
            points.add(new GrowthPoint(cursor.toString(), added, cumulative));
            cursor = cursor.plusMonths(1);
        }

        return points;
    }

    /**
     * Ratings 1-5 plus an explicit "Unrated" bucket. Every bucket is emitted even at zero
     * so the bar chart keeps a stable x-axis as the user rates things.
     */
    private List<LabelledCount> buildRatingDistribution(List<LibraryAlbum> albums) {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (int star = 1; star <= 5; star++) {
            counts.put(star + "★", 0L);
        }
        counts.put("Unrated", 0L);

        for (LibraryAlbum album : albums) {
            String key = album.getUserRating() == null
                    ? "Unrated"
                    : album.getUserRating() + "★";
            counts.merge(key, 1L, Long::sum);
        }

        return counts.entrySet().stream()
                .map(e -> new LabelledCount(e.getKey(), e.getValue()))
                .sorted(Comparator.comparing(LabelledCount::label))
                .toList();
    }
}
