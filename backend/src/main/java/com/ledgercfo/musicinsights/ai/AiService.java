package com.ledgercfo.musicinsights.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ledgercfo.musicinsights.ai.dto.AiDtos.AiStatusResponse;
import com.ledgercfo.musicinsights.ai.dto.AiDtos.InsightsResponse;
import com.ledgercfo.musicinsights.ai.dto.AiDtos.LibraryQueryFilter;
import com.ledgercfo.musicinsights.ai.dto.AiDtos.NlQueryResponse;
import com.ledgercfo.musicinsights.analytics.AnalyticsService;
import com.ledgercfo.musicinsights.analytics.dto.AnalyticsDtos.AnalyticsResponse;
import com.ledgercfo.musicinsights.library.LibraryAlbum;
import com.ledgercfo.musicinsights.library.LibraryAlbumRepository;
import com.ledgercfo.musicinsights.library.LibraryMapper;
import com.ledgercfo.musicinsights.library.LibrarySpecifications;
import com.ledgercfo.musicinsights.library.dto.LibraryDtos.LibraryAlbumResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * The AI feature: ask a question about your own library in plain English.
 *
 * <p>The design keeps the model on the planning step only. GLM-5.2 turns the question
 * into a {@link LibraryQueryFilter}; the filter is sanitised, executed as a parameterised
 * JPA Specification scoped to the caller, and only the rows that actually matched are
 * sent back to the model to be summarised. The model never sees another user's data,
 * never emits a query string, and never decides what the result set is.
 *
 * <p>Every LLM step is independently degradable: a planning failure falls back to
 * {@link FallbackNlParser}, and a summarisation failure falls back to a generated
 * sentence. The endpoint answers even with no API key configured at all.
 */
@Service
public class AiService {

    private static final Logger log = LoggerFactory.getLogger(AiService.class);

    /** How many matched rows are shown to the model when it writes the answer. */
    private static final int MAX_ROWS_IN_PROMPT = 40;

    private static final String NOTICE_NO_KEY =
            "AI is running in offline mode: no NVIDIA NIM API key is configured, so the "
                    + "question was interpreted by the built-in rule-based parser.";
    private static final String NOTICE_LLM_FAILED =
            "The AI service was unreachable, so the question was interpreted by the "
                    + "built-in rule-based parser.";

    private final LlmClient llmClient;
    private final FallbackNlParser fallbackParser;
    private final FilterValidator filterValidator;
    private final LibraryAlbumRepository repository;
    private final LibraryMapper libraryMapper;
    private final AnalyticsService analyticsService;
    private final ObjectMapper objectMapper;

    public AiService(LlmClient llmClient, FallbackNlParser fallbackParser,
                     FilterValidator filterValidator, LibraryAlbumRepository repository,
                     LibraryMapper libraryMapper, AnalyticsService analyticsService,
                     ObjectMapper objectMapper) {
        this.llmClient = llmClient;
        this.fallbackParser = fallbackParser;
        this.filterValidator = filterValidator;
        this.repository = repository;
        this.libraryMapper = libraryMapper;
        this.analyticsService = analyticsService;
        this.objectMapper = objectMapper;
    }

    public AiStatusResponse status() {
        return new AiStatusResponse(
                llmClient.isEnabled(), llmClient.providerName(), llmClient.modelName());
    }

    @Transactional(readOnly = true)
    public NlQueryResponse ask(Long userId, String question) {
        PlanResult plan = planQuery(question);
        LibraryQueryFilter filter = filterValidator.sanitize(plan.filter());

        List<LibraryAlbum> matches = executeFilter(userId, filter);
        List<LibraryAlbumResponse> results = matches.stream()
                .map(libraryMapper::toResponse)
                .toList();

        String interpretation = filterValidator.describe(filter);
        String answer = writeAnswer(question, results, plan.notice() == null);

        return new NlQueryResponse(
                question,
                interpretation,
                answer,
                filter,
                results.size(),
                results,
                plan.plannedBy(),
                plan.notice());
    }

    @Transactional(readOnly = true)
    public InsightsResponse insights(Long userId) {
        AnalyticsResponse analytics = analyticsService.buildAnalytics(userId);

        if (analytics.summary().totalAlbums() == 0) {
            return new InsightsResponse(
                    "Your library is empty, so there is nothing to analyse yet.",
                    List.of(),
                    List.of("Search the catalog and save a few albums to unlock insights."),
                    "rules",
                    null);
        }

        if (!llmClient.isEnabled()) {
            return deterministicInsights(analytics, NOTICE_NO_KEY);
        }

        try {
            String raw = llmClient.complete(AiPrompts.INSIGHTS_SYSTEM,
                    renderAnalyticsForPrompt(analytics));
            String json = JsonExtractor.extractJsonObject(raw);

            if (json != null) {
                LlmInsights parsed = objectMapper.readValue(json, LlmInsights.class);
                if (parsed.summary != null && !parsed.summary.isBlank()) {
                    return new InsightsResponse(
                            parsed.summary,
                            parsed.highlights == null ? List.of() : parsed.highlights,
                            parsed.recommendations == null ? List.of() : parsed.recommendations,
                            llmClient.modelName(),
                            null);
                }
            }
            log.warn("Insights response from {} was not usable JSON; using rule-based summary",
                    llmClient.modelName());

        } catch (Exception ex) {
            log.warn("Insights generation failed, using rule-based summary: {}", ex.getMessage());
        }

        return deterministicInsights(analytics, NOTICE_LLM_FAILED);
    }

    // --- Planning -------------------------------------------------------------------

    private record PlanResult(LibraryQueryFilter filter, String plannedBy, String notice) {
    }

    private PlanResult planQuery(String question) {
        if (!llmClient.isEnabled()) {
            return new PlanResult(fallbackParser.parse(question), "fallback", NOTICE_NO_KEY);
        }

        try {
            String raw = llmClient.complete(AiPrompts.QUERY_PLANNER_SYSTEM,
                    "Question: " + question);
            String json = JsonExtractor.extractJsonObject(raw);

            if (json == null) {
                log.warn("Planner returned no JSON object; falling back to rule parser");
                return new PlanResult(fallbackParser.parse(question), "fallback",
                        NOTICE_LLM_FAILED);
            }

            LibraryQueryFilter filter =
                    objectMapper.readValue(json, LibraryQueryFilter.class);
            return new PlanResult(filter, llmClient.modelName(), null);

        } catch (Exception ex) {
            log.warn("Query planning via {} failed ({}); falling back to rule parser",
                    llmClient.modelName(), ex.getMessage());
            return new PlanResult(fallbackParser.parse(question), "fallback", NOTICE_LLM_FAILED);
        }
    }

    private List<LibraryAlbum> executeFilter(Long userId, LibraryQueryFilter filter) {
        Sort.Direction direction = "asc".equals(filter.sortDirection())
                ? Sort.Direction.ASC
                : Sort.Direction.DESC;

        String sortBy = filter.sortBy() == null ? "createdAt" : filter.sortBy();
        int limit = filter.limit() == null ? 50 : filter.limit();

        /*
         * Sorting by a nullable column (rating, release date, track count) would otherwise
         * let NULLs lead in Postgres on DESC. Adding id as a tiebreaker also keeps the
         * ordering stable between identical requests.
         */
        Sort sort = Sort.by(direction, sortBy).and(Sort.by(Sort.Direction.DESC, "id"));

        return repository.findAll(
                LibrarySpecifications.forUserWithFilter(userId, filter),
                PageRequest.of(0, limit, sort)).getContent();
    }

    // --- Answer generation ----------------------------------------------------------

    private String writeAnswer(String question, List<LibraryAlbumResponse> results,
                               boolean llmAvailable) {
        if (!llmAvailable || !llmClient.isEnabled()) {
            return deterministicAnswer(results);
        }

        try {
            String raw = llmClient.complete(AiPrompts.ANSWER_SYSTEM,
                    renderResultsForPrompt(question, results));
            String prose = JsonExtractor.stripReasoning(raw);
            return prose.isBlank() ? deterministicAnswer(results) : prose;

        } catch (Exception ex) {
            log.warn("Answer generation failed, using deterministic summary: {}",
                    ex.getMessage());
            return deterministicAnswer(results);
        }
    }

    private String deterministicAnswer(List<LibraryAlbumResponse> results) {
        if (results.isEmpty()) {
            return "No albums in your library match that question. "
                    + "Try relaxing the genre, year range or rating.";
        }

        String topArtists = results.stream()
                .map(LibraryAlbumResponse::artistName)
                .filter(Objects::nonNull)
                .distinct()
                .limit(3)
                .collect(Collectors.joining(", "));

        return "Found %d matching album%s in your library%s.".formatted(
                results.size(),
                results.size() == 1 ? "" : "s",
                topArtists.isBlank() ? "" : ", including work by " + topArtists);
    }

    // --- Prompt rendering -----------------------------------------------------------

    /**
     * Renders matched rows as a compact table. Only the fields needed to answer are
     * included &mdash; ids and artwork URLs would just burn tokens.
     */
    private String renderResultsForPrompt(String question,
                                          List<LibraryAlbumResponse> results) {
        StringBuilder sb = new StringBuilder();
        sb.append("Question: ").append(question).append("\n\n");
        sb.append("Matching albums (").append(results.size()).append(" total");

        if (results.size() > MAX_ROWS_IN_PROMPT) {
            sb.append(", showing the first ").append(MAX_ROWS_IN_PROMPT);
        }
        sb.append("):\n");

        if (results.isEmpty()) {
            sb.append("(none)\n");
            return sb.toString();
        }

        sb.append("title | artist | genre | release year | tracks | your rating\n");
        results.stream().limit(MAX_ROWS_IN_PROMPT).forEach(a -> sb
                .append(nullSafe(a.title())).append(" | ")
                .append(nullSafe(a.artistName())).append(" | ")
                .append(nullSafe(a.genre())).append(" | ")
                .append(a.releaseDate() == null ? "-" : a.releaseDate().getYear()).append(" | ")
                .append(a.trackCount() == null ? "-" : a.trackCount()).append(" | ")
                .append(a.userRating() == null ? "unrated" : a.userRating() + "/5")
                .append('\n'));

        return sb.toString();
    }

    private String renderAnalyticsForPrompt(AnalyticsResponse analytics) {
        var summary = analytics.summary();
        StringBuilder sb = new StringBuilder();

        sb.append("Library statistics:\n")
                .append("- total albums: ").append(summary.totalAlbums()).append('\n')
                .append("- distinct artists: ").append(summary.distinctArtists()).append('\n')
                .append("- distinct genres: ").append(summary.distinctGenres()).append('\n')
                .append("- total tracks: ").append(summary.totalTracks()).append('\n')
                .append("- average rating: ")
                .append(summary.averageRating() == null ? "none yet" : summary.averageRating())
                .append(" (").append(summary.ratedAlbums()).append(" rated)\n")
                .append("- release years span: ")
                .append(summary.earliestReleaseYear() == null ? "-" : summary.earliestReleaseYear())
                .append(" to ")
                .append(summary.latestReleaseYear() == null ? "-" : summary.latestReleaseYear())
                .append('\n');

        sb.append("\nAlbums per genre:\n");
        analytics.albumsByGenre().forEach(g -> sb
                .append("- ").append(g.label()).append(": ").append(g.count()).append('\n'));

        sb.append("\nTop artists:\n");
        analytics.topArtists().forEach(a -> sb
                .append("- ").append(a.label()).append(": ").append(a.count()).append('\n'));

        sb.append("\nReleases per year:\n");
        analytics.releasesByYear().forEach(y -> sb
                .append("- ").append(y.year()).append(": ").append(y.count()).append('\n'));

        return sb.toString();
    }

    // --- Deterministic insights -----------------------------------------------------

    /**
     * Rule-based equivalent of the LLM insight, used whenever the model is unavailable.
     * Says less, but everything it says is derived directly from the aggregates.
     */
    private InsightsResponse deterministicInsights(AnalyticsResponse analytics, String notice) {
        var summary = analytics.summary();
        List<String> highlights = new ArrayList<>();
        List<String> recommendations = new ArrayList<>();

        String topGenre = analytics.albumsByGenre().isEmpty()
                ? null
                : analytics.albumsByGenre().getFirst().label();
        String topArtist = analytics.topArtists().isEmpty()
                ? null
                : analytics.topArtists().getFirst().label();

        StringBuilder prose = new StringBuilder();
        prose.append("Your library holds ").append(summary.totalAlbums())
                .append(" album").append(summary.totalAlbums() == 1 ? "" : "s")
                .append(" from ").append(summary.distinctArtists())
                .append(" artist").append(summary.distinctArtists() == 1 ? "" : "s")
                .append(" across ").append(summary.distinctGenres())
                .append(" genre").append(summary.distinctGenres() == 1 ? "" : "s").append('.');

        if (topGenre != null) {
            prose.append(" It leans towards ").append(topGenre).append('.');
            highlights.add("Most saved genre: " + topGenre + " ("
                    + analytics.albumsByGenre().getFirst().count() + " albums)");
        }
        if (topArtist != null) {
            highlights.add("Most saved artist: " + topArtist + " ("
                    + analytics.topArtists().getFirst().count() + " albums)");
        }
        if (summary.earliestReleaseYear() != null && summary.latestReleaseYear() != null) {
            highlights.add("Release years span " + summary.earliestReleaseYear()
                    + " to " + summary.latestReleaseYear());
        }
        if (summary.totalTracks() > 0) {
            highlights.add("Roughly " + summary.totalTracks() + " tracks saved in total");
        }

        long unrated = summary.totalAlbums() - summary.ratedAlbums();
        if (unrated > 0) {
            recommendations.add("Rate the " + unrated
                    + " unrated album" + (unrated == 1 ? "" : "s")
                    + " to sharpen these insights.");
        }
        if (analytics.albumsByGenre().size() <= 2) {
            recommendations.add("Your genre mix is narrow - try searching an adjacent genre.");
        } else if (topGenre != null) {
            recommendations.add("Explore more outside " + topGenre + " to broaden the mix.");
        }

        return new InsightsResponse(prose.toString(), highlights, recommendations,
                "rules", notice);
    }

    private static String nullSafe(String value) {
        return value == null || value.isBlank() ? "-" : value;
    }

    /** Loose binding for the insights JSON; unknown fields are ignored. */
    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
    private static final class LlmInsights {
        public String summary;
        public List<String> highlights;
        public List<String> recommendations;
    }
}
