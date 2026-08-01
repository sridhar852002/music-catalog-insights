package com.ledgercfo.musicinsights.analytics;

import com.ledgercfo.musicinsights.analytics.dto.AnalyticsDtos.AnalyticsResponse;
import com.ledgercfo.musicinsights.auth.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/analytics")
@Tag(name = "Analytics")
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    public AnalyticsController(AnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    @GetMapping
    @Operation(summary = "All dashboard aggregations for the caller's library",
            description = "Returns summary tiles plus six chart datasets: genre split, "
                    + "top artists, releases by year, track-count histogram, library "
                    + "growth over time, and rating distribution.")
    public ResponseEntity<AnalyticsResponse> analytics(
            @AuthenticationPrincipal AuthenticatedUser user) {
        return ResponseEntity.ok(analyticsService.buildAnalytics(user.id()));
    }
}
