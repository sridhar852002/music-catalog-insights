package com.ledgercfo.musicinsights.analytics.dto;

import java.util.List;

/** Aggregations that drive the analytics dashboard. */
public final class AnalyticsDtos {

    private AnalyticsDtos() {
    }

    public record LabelledCount(String label, long count) {
    }

    public record YearCount(int year, long count) {
    }

    /** One bucket of the track-count histogram, e.g. "11-15" tracks. */
    public record HistogramBucket(String label, int lowerBound, Integer upperBound, long count) {
    }

    /** Cumulative library size over time, sampled per calendar month. */
    public record GrowthPoint(String month, long added, long cumulative) {
    }

    public record Summary(
            long totalAlbums,
            long distinctArtists,
            long distinctGenres,
            long totalTracks,
            Double averageRating,
            long ratedAlbums,
            Integer earliestReleaseYear,
            Integer latestReleaseYear) {
    }

    /**
     * Everything the dashboard needs in one response.
     *
     * <p>Six aggregations in a single payload rather than six endpoints: they are all
     * derived from the same table scan, and one request keeps the dashboard from showing
     * charts that disagree with each other mid-load.
     */
    public record AnalyticsResponse(
            Summary summary,
            List<LabelledCount> albumsByGenre,          // Pie / donut
            List<LabelledCount> topArtists,             // Horizontal bar
            List<YearCount> releasesByYear,             // Bar
            List<HistogramBucket> trackCountHistogram,  // Histogram
            List<GrowthPoint> libraryGrowth,            // Line
            List<LabelledCount> ratingDistribution) {   // Bar
    }
}
