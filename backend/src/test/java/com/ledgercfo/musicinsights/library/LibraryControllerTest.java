package com.ledgercfo.musicinsights.library;

import com.ledgercfo.musicinsights.auth.AuthenticatedUser;
import com.ledgercfo.musicinsights.auth.JwtAuthenticationFilter;
import com.ledgercfo.musicinsights.auth.JwtService;
import com.ledgercfo.musicinsights.common.ApiException;
import com.ledgercfo.musicinsights.config.AppProperties;
import com.ledgercfo.musicinsights.config.SecurityConfig;
import com.ledgercfo.musicinsights.library.dto.LibraryDtos.LibraryAlbumResponse;
import com.ledgercfo.musicinsights.library.dto.LibraryDtos.UpdateLibraryAlbumRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(LibraryController.class)
@Import({SecurityConfig.class, LibraryControllerTest.TestConfig.class})
class LibraryControllerTest {

    private static final AuthenticatedUser PRINCIPAL =
            new AuthenticatedUser(1L, "demo@example.com", "Demo");

    @Autowired private MockMvc mockMvc;

    @MockitoBean private LibraryService libraryService;

    /**
     * The security filter chain is exercised for real rather than mocked. A mocked
     * {@link JwtAuthenticationFilter} would never call {@code filterChain.doFilter(..)},
     * so every request would short-circuit to an empty 200 and the tests would assert
     * nothing about the controller at all.
     */
    @TestConfiguration
    static class TestConfig {
        @Bean
        AppProperties appProperties() {
            return new AppProperties(
                    new AppProperties.Jwt(
                            "test-secret-key-that-is-long-enough-for-hs256!",
                            "music-insights", 60),
                    new AppProperties.Cors(List.of("http://localhost:3000")),
                    new AppProperties.Itunes("https://itunes.apple.com", "US",
                            3000, 8000, 10, 500),
                    new AppProperties.Ai("nvidia-nim", "https://x/v1", "", "z-ai/glm-5.2",
                            0.2, 0.7, 2048, 5000, 60000));
        }

        @Bean
        JwtService jwtService(AppProperties properties) {
            return new JwtService(properties);
        }

        @Bean
        JwtAuthenticationFilter jwtAuthenticationFilter(JwtService jwtService) {
            return new JwtAuthenticationFilter(jwtService);
        }
    }

    private static LibraryAlbumResponse sample() {
        return new LibraryAlbumResponse(10L, 1122782080L, "Parachutes", "Coldplay",
                "Alternative", LocalDate.of(2000, 7, 10), 10, null,
                "https://art.jpg", (short) 5, "Great", Instant.now(), Instant.now());
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor asUser() {
        return SecurityMockMvcRequestPostProcessors.authentication(
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                        PRINCIPAL, null, List.of()));
    }

    @Test
    @DisplayName("GET /api/library without a token is 401")
    void listRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/library"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("GET /api/library returns a paged envelope")
    void listReturnsPagedEnvelope() throws Exception {
        when(libraryService.list(eq(1L), any()))
                .thenReturn(new PageImpl<>(List.of(sample())));

        mockMvc.perform(get("/api/library").with(asUser()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].title").value("Parachutes"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.first").value(true));
    }

    @Test
    @DisplayName("GET /api/library rejects a sort key outside the whitelist")
    void listRejectsUnknownSortKey() throws Exception {
        mockMvc.perform(get("/api/library").param("sort", "passwordHash").with(asUser()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    @DisplayName("GET /api/library rejects an out-of-range page size")
    void listRejectsOversizedPage() throws Exception {
        mockMvc.perform(get("/api/library").param("size", "5000").with(asUser()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    @DisplayName("POST /api/library returns 201 with a Location header")
    void createReturnsCreated() throws Exception {
        when(libraryService.create(eq(1L), any())).thenReturn(sample());

        mockMvc.perform(post("/api/library")
                        .with(asUser())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"appleCatalogId":1122782080,"title":"Parachutes",
                                 "artistName":"Coldplay"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .header().string("Location",
                                org.hamcrest.Matchers.endsWith("/api/library/10")))
                .andExpect(jsonPath("$.id").value(10));
    }

    @Test
    @DisplayName("POST /api/library rejects a missing catalog id with field errors")
    void createValidatesBody() throws Exception {
        mockMvc.perform(post("/api/library")
                        .with(asUser())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"No id\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("appleCatalogId"));
    }

    @Test
    @DisplayName("POST /api/library surfaces a duplicate as 409")
    void createSurfacesConflict() throws Exception {
        when(libraryService.create(eq(1L), any()))
                .thenThrow(new ApiException.Conflict("This album is already in your library"));

        mockMvc.perform(post("/api/library")
                        .with(asUser())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"appleCatalogId\":1122782080,\"title\":\"P\","
                                + "\"artistName\":\"C\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));
    }

    @Test
    @DisplayName("PUT /api/library/{id} rejects a rating outside 1-5")
    void updateValidatesRating() throws Exception {
        mockMvc.perform(put("/api/library/10")
                        .with(asUser())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userRating\":9}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("userRating"));
    }

    @Test
    @DisplayName("PUT /api/library/{id} updates rating and notes")
    void updateSucceeds() throws Exception {
        when(libraryService.update(eq(1L), eq(10L), any(UpdateLibraryAlbumRequest.class)))
                .thenReturn(sample());

        mockMvc.perform(put("/api/library/10")
                        .with(asUser())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userRating\":5,\"userNotes\":\"Great\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userRating").value(5));
    }

    @Test
    @DisplayName("DELETE /api/library/{id} returns 204")
    void deleteReturnsNoContent() throws Exception {
        mockMvc.perform(delete("/api/library/10").with(asUser()))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("a missing row surfaces as 404 in the standard error shape")
    void missingRowIsNotFound() throws Exception {
        when(libraryService.get(eq(1L), eq(999L)))
                .thenThrow(new ApiException.NotFound("Library album 999 was not found"));

        mockMvc.perform(get("/api/library/999").with(asUser()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.path").value("/api/library/999"));
    }
}
