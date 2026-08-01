package com.ledgercfo.musicinsights.ai;

import com.ledgercfo.musicinsights.ai.dto.AiDtos.LibraryQueryFilter;
import org.springframework.stereotype.Component;

import java.time.Year;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rule-based natural-language parser used when the LLM is unavailable.
 *
 * <p>It exists so the AI feature has a floor rather than an outage: with no API key set,
 * an expired key, a rate limit, or a NIM timeout, the endpoint still answers instead of
 * returning 503. It handles the common shapes &mdash; decades ("from the 90s"), explicit
 * years, genre words, rating and track-count thresholds, and quoted artist names &mdash;
 * and the response is always labelled {@code plannedBy: "fallback"} so a degraded answer
 * is never passed off as a model-generated one.
 *
 * <p>It is intentionally not an attempt to reimplement the model. Anything it cannot
 * recognise simply widens the filter, and the user sees their whole library rather than
 * a wrong subset.
 */
@Component
public class FallbackNlParser {

    /** Genre words worth recognising, mapped to the terms Apple actually uses. */
    private static final List<GenreRule> GENRE_RULES = List.of(
            new GenreRule(Set.of("rock"), "Rock"),
            new GenreRule(Set.of("alternative", "indie", "alt"), "Alternative"),
            new GenreRule(Set.of("pop"), "Pop"),
            new GenreRule(Set.of("hip hop", "hip-hop", "rap"), "Hip-Hop"),
            new GenreRule(Set.of("jazz"), "Jazz"),
            new GenreRule(Set.of("classical", "orchestral"), "Classical"),
            new GenreRule(Set.of("electronic", "edm", "techno", "house"), "Electronic"),
            new GenreRule(Set.of("metal"), "Metal"),
            new GenreRule(Set.of("country"), "Country"),
            new GenreRule(Set.of("r&b", "rnb", "soul"), "R&B/Soul"),
            new GenreRule(Set.of("folk"), "Folk"),
            new GenreRule(Set.of("punk"), "Punk"),
            new GenreRule(Set.of("blues"), "Blues"),
            new GenreRule(Set.of("reggae"), "Reggae"),
            new GenreRule(Set.of("soundtrack", "score"), "Soundtrack"));

    private record GenreRule(Set<String> keywords, String canonical) {
    }

    // "the 90s", "1990s", "'90s"
    private static final Pattern DECADE =
            Pattern.compile("\\b(?:the\\s+)?'?((?:19|20)?\\d0)'?s\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern EXPLICIT_YEAR = Pattern.compile("\\b(19\\d{2}|20\\d{2})\\b");
    private static final Pattern BETWEEN_YEARS = Pattern.compile(
            "\\bbetween\\s+(19\\d{2}|20\\d{2})\\s+and\\s+(19\\d{2}|20\\d{2})\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern AFTER_YEAR = Pattern.compile(
            "\\b(?:after|since|from|newer than)\\s+(19\\d{2}|20\\d{2})\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern BEFORE_YEAR = Pattern.compile(
            "\\b(?:before|until|older than|up to)\\s+(19\\d{2}|20\\d{2})\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern MIN_TRACKS = Pattern.compile(
            "\\b(?:at least|more than|over|minimum(?: of)?|\\u2265)\\s+(\\d{1,4})\\s*(?:\\+\\s*)?tracks?\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern PLUS_TRACKS = Pattern.compile(
            "\\b(\\d{1,4})\\s*\\+\\s*tracks?\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern MAX_TRACKS = Pattern.compile(
            "\\b(?:at most|fewer than|less than|under|no more than|\\u2264)\\s+(\\d{1,4})\\s*tracks?\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern MIN_RATING = Pattern.compile(
            "\\b(?:at least|rated|minimum(?: of)?|\\u2265)\\s*(\\d)\\s*(?:star|\\u2605)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern EXACT_RATING = Pattern.compile(
            "\\b(\\d)[\\s-]*(?:star|\\u2605)", Pattern.CASE_INSENSITIVE);

    // by "Radiohead" / by Radiohead
    private static final Pattern BY_ARTIST = Pattern.compile(
            "\\bby\\s+(?:\"([^\"]{1,80})\"|'([^']{1,80})'|([A-Z][\\w.&'-]*(?:\\s+[A-Z][\\w.&'-]*){0,3}))");
    private static final Pattern QUOTED = Pattern.compile("[\"'\\u201c]([^\"'\\u201d]{2,80})[\"'\\u201d]");

    public LibraryQueryFilter parse(String question) {
        if (question == null || question.isBlank()) {
            return LibraryQueryFilter.empty();
        }

        String q = question.trim();
        String lower = q.toLowerCase(Locale.ROOT);

        Integer fromYear = null;
        Integer toYear = null;

        Matcher between = BETWEEN_YEARS.matcher(q);
        if (between.find()) {
            fromYear = Integer.parseInt(between.group(1));
            toYear = Integer.parseInt(between.group(2));
        } else {
            Matcher after = AFTER_YEAR.matcher(q);
            Matcher before = BEFORE_YEAR.matcher(q);
            boolean matchedBound = false;

            if (after.find()) {
                fromYear = Integer.parseInt(after.group(1));
                matchedBound = true;
            }
            if (before.find()) {
                toYear = Integer.parseInt(before.group(1));
                matchedBound = true;
            }

            if (!matchedBound) {
                Matcher decade = DECADE.matcher(q);
                if (decade.find()) {
                    int decadeStart = normaliseDecade(decade.group(1));
                    fromYear = decadeStart;
                    toYear = decadeStart + 9;
                } else {
                    Matcher year = EXPLICIT_YEAR.matcher(q);
                    if (year.find()) {
                        fromYear = Integer.parseInt(year.group(1));
                        toYear = fromYear;
                    }
                }
            }
        }

        Integer minTracks = firstIntGroup(MIN_TRACKS.matcher(q));
        if (minTracks == null) {
            minTracks = firstIntGroup(PLUS_TRACKS.matcher(q));
        }
        Integer maxTracks = firstIntGroup(MAX_TRACKS.matcher(q));

        Integer minRating = firstIntGroup(MIN_RATING.matcher(q));
        Boolean unratedOnly = lower.contains("unrated")
                || lower.contains("not rated")
                || lower.contains("no rating")
                ? Boolean.TRUE
                : null;

        if (minRating == null && unratedOnly == null) {
            Matcher exact = EXACT_RATING.matcher(q);
            if (exact.find()) {
                minRating = Integer.parseInt(exact.group(1));
            }
        }

        List<String> genres = matchGenres(lower);

        String artist = extractArtist(q);

        // A quoted phrase that wasn't consumed as an artist is treated as a title hint.
        String titleContains = null;
        if (artist == null) {
            Matcher quoted = QUOTED.matcher(q);
            if (quoted.find()) {
                titleContains = quoted.group(1);
            }
        }

        String sortBy = inferSort(lower);
        String direction = lower.contains("oldest")
                || lower.contains("earliest")
                || lower.contains("shortest")
                || lower.contains("lowest")
                ? "asc"
                : "desc";

        return new LibraryQueryFilter(
                titleContains,
                artist,
                genres.isEmpty() ? null : genres,
                fromYear,
                toYear,
                minTracks,
                maxTracks,
                minRating,
                null,
                unratedOnly,
                null,
                sortBy,
                direction,
                50);
    }

    private List<String> matchGenres(String lowerQuestion) {
        Set<String> matched = new LinkedHashSet<>();
        for (GenreRule rule : GENRE_RULES) {
            for (String keyword : rule.keywords()) {
                if (containsWord(lowerQuestion, keyword)) {
                    matched.add(rule.canonical());
                    break;
                }
            }
        }
        return new ArrayList<>(matched);
    }

    /**
     * Word-boundary match so "rap" does not fire on "rapture" and "pop" does not fire on
     * "popular" - both of which appear in ordinary questions about a music library.
     */
    private static boolean containsWord(String haystack, String needle) {
        Pattern p = Pattern.compile("\\b" + Pattern.quote(needle) + "\\b");
        return p.matcher(haystack).find();
    }

    private String extractArtist(String question) {
        Matcher m = BY_ARTIST.matcher(question);
        if (m.find()) {
            for (int group = 1; group <= 3; group++) {
                String value = m.group(group);
                if (value != null && !value.isBlank()) {
                    return value.trim();
                }
            }
        }
        return null;
    }

    private String inferSort(String lower) {
        if (lower.contains("rating") || lower.contains("star") || lower.contains("best")
                || lower.contains("favourite") || lower.contains("favorite")) {
            return "userRating";
        }
        if (lower.contains("newest") || lower.contains("oldest") || lower.contains("release")
                || lower.contains("year") || lower.contains("decade")) {
            return "releaseDate";
        }
        if (lower.contains("track") || lower.contains("longest") || lower.contains("shortest")) {
            return "trackCount";
        }
        if (lower.contains("alphabetical") || lower.contains("title") || lower.contains("name")) {
            return "title";
        }
        return "createdAt";
    }

    /** "90s" -> 1990, "2010s" -> 2010, "20s" -> 2020. */
    private static int normaliseDecade(String raw) {
        int value = Integer.parseInt(raw);
        if (value >= 1900) {
            return value;
        }
        // Two-digit decade: 90 -> 1990, 00/10/20 -> 2000s.
        int currentTwoDigitYear = Year.now().getValue() % 100;
        return value > currentTwoDigitYear ? 1900 + value : 2000 + value;
    }

    private static Integer firstIntGroup(Matcher matcher) {
        return matcher.find() ? Integer.valueOf(matcher.group(1)) : null;
    }
}
