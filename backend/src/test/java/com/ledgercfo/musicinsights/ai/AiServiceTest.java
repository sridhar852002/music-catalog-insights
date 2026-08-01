package com.ledgercfo.musicinsights.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ledgercfo.musicinsights.ai.dto.AiDtos.NlQueryResponse;
import com.ledgercfo.musicinsights.analytics.AnalyticsService;
import com.ledgercfo.musicinsights.common.ApiException;
import com.ledgercfo.musicinsights.library.LibraryAlbum;
import com.ledgercfo.musicinsights.library.LibraryAlbumRepository;
import com.ledgercfo.musicinsights.library.LibraryMapper;
import com.ledgercfo.musicinsights.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Focused on the degradation contract: the endpoint must answer whether or not the model
 * is reachable, and must always tell the caller which path produced the answer.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AiServiceTest {

    private static final Long USER_ID = 1L;

    @Mock private LlmClient llmClient;
    @Mock private LibraryAlbumRepository repository;
    @Mock private AnalyticsService analyticsService;

    private AiService service;

    @BeforeEach
    void setUp() {
        service = new AiService(llmClient, new FallbackNlParser(), new FilterValidator(),
                repository, new LibraryMapper(), analyticsService, new ObjectMapper());

        when(llmClient.modelName()).thenReturn("z-ai/glm-5.2");
        when(llmClient.providerName()).thenReturn("nvidia-nim");
        when(repository.findAll(any(Specification.class), any(org.springframework.data.domain.Pageable.class)))
                .thenReturn(page(List.of(album("Kind of Blue", "Miles Davis", "Jazz", 1959))));
    }

    private static Page<LibraryAlbum> page(List<LibraryAlbum> content) {
        return new PageImpl<>(content);
    }

    private static LibraryAlbum album(String title, String artist, String genre, int year) {
        LibraryAlbum a = new LibraryAlbum(new User("u@e.com", "h", "U"), 1L, title, artist);
        a.setGenre(genre);
        a.setReleaseDate(LocalDate.of(year, 1, 1));
        a.setTrackCount(5);
        ReflectionTestUtils.setField(a, "createdAt", Instant.now());
        ReflectionTestUtils.setField(a, "updatedAt", Instant.now());
        return a;
    }

    @Test
    @DisplayName("with no API key the rule parser plans the query and the response says so")
    void fallsBackWhenNoApiKey() {
        when(llmClient.isEnabled()).thenReturn(false);

        NlQueryResponse response = service.ask(USER_ID, "jazz albums from the 50s");

        assertThat(response.plannedBy()).isEqualTo("fallback");
        assertThat(response.notice()).contains("no NVIDIA NIM API key");
        assertThat(response.filter().genres()).containsExactly("Jazz");
        assertThat(response.filter().releasedFromYear()).isEqualTo(1950);
        assertThat(response.matchCount()).isEqualTo(1);
        // The model must not be called at all when it is disabled.
        verify(llmClient, never()).complete(any(), any());
    }

    @Test
    @DisplayName("a valid LLM plan is used and attributed to the model")
    void usesLlmPlanWhenAvailable() {
        when(llmClient.isEnabled()).thenReturn(true);
        when(llmClient.complete(any(), any()))
                .thenReturn("{\"genres\":[\"Jazz\"],\"minRating\":4,\"limit\":10}")
                .thenReturn("You have one jazz album rated 4 or above.");

        NlQueryResponse response = service.ask(USER_ID, "my best jazz");

        assertThat(response.plannedBy()).isEqualTo("z-ai/glm-5.2");
        assertThat(response.notice()).isNull();
        assertThat(response.filter().genres()).containsExactly("Jazz");
        assertThat(response.filter().minRating()).isEqualTo(4);
        assertThat(response.answer()).isEqualTo("You have one jazz album rated 4 or above.");
    }

    @Test
    @DisplayName("an LLM outage degrades to the rule parser instead of erroring")
    void fallsBackWhenLlmThrows() {
        when(llmClient.isEnabled()).thenReturn(true);
        when(llmClient.complete(any(), any()))
                .thenThrow(new ApiException.UpstreamUnavailable("NIM down", null));

        NlQueryResponse response = service.ask(USER_ID, "rock albums from the 90s");

        assertThat(response.plannedBy()).isEqualTo("fallback");
        assertThat(response.notice()).contains("unreachable");
        assertThat(response.filter().releasedFromYear()).isEqualTo(1990);
    }

    @Test
    @DisplayName("non-JSON model output degrades to the rule parser")
    void fallsBackWhenLlmReturnsProse() {
        when(llmClient.isEnabled()).thenReturn(true);
        when(llmClient.complete(any(), any()))
                .thenReturn("I'm sorry, I can't produce that.");

        NlQueryResponse response = service.ask(USER_ID, "metal albums");

        assertThat(response.plannedBy()).isEqualTo("fallback");
        assertThat(response.filter().genres()).containsExactly("Metal");
    }

    @Test
    @DisplayName("a hostile plan is sanitised before it reaches the query layer")
    void sanitisesHostilePlan() {
        when(llmClient.isEnabled()).thenReturn(true);
        when(llmClient.complete(any(), any()))
                .thenReturn("{\"sortBy\":\"'; DROP TABLE users --\",\"limit\":999999,"
                        + "\"minRating\":42}")
                .thenReturn("Here you go.");

        NlQueryResponse response = service.ask(USER_ID, "everything");

        assertThat(response.filter().sortBy()).isEqualTo("createdAt");
        assertThat(response.filter().limit()).isEqualTo(200);
        assertThat(response.filter().minRating()).isEqualTo(5);
    }

    @Test
    @DisplayName("a planning success followed by an answer failure still returns results")
    void survivesAnswerGenerationFailure() {
        when(llmClient.isEnabled()).thenReturn(true);
        when(llmClient.complete(any(), any()))
                .thenReturn("{\"genres\":[\"Jazz\"]}")
                .thenThrow(new ApiException.UpstreamUnavailable("timeout", null));

        NlQueryResponse response = service.ask(USER_ID, "jazz");

        assertThat(response.matchCount()).isEqualTo(1);
        assertThat(response.answer()).contains("Found 1 matching album");
    }

    @Test
    @DisplayName("status reports whether a live model is configured")
    void reportsStatus() {
        when(llmClient.isEnabled()).thenReturn(true);

        var status = service.status();

        assertThat(status.enabled()).isTrue();
        assertThat(status.provider()).isEqualTo("nvidia-nim");
        assertThat(status.model()).isEqualTo("z-ai/glm-5.2");
    }
}
