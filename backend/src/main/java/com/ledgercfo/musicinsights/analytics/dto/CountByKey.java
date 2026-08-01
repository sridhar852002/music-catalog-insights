package com.ledgercfo.musicinsights.analytics.dto;

/**
 * Spring Data interface projection for {@code GROUP BY <something> -> COUNT(*)} queries.
 * Shared by the genre and artist aggregations.
 */
public interface CountByKey {

    String getKey();

    long getCount();
}
