package com.ledgercfo.musicinsights.search;

import com.ledgercfo.musicinsights.auth.AuthenticatedUser;
import com.ledgercfo.musicinsights.search.dto.SearchDtos.SearchResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/search")
@Validated
@Tag(name = "Catalog search")
public class SearchController {

    private final SearchService searchService;

    public SearchController(SearchService searchService) {
        this.searchService = searchService;
    }

    @GetMapping
    @Operation(summary = "Search the public iTunes catalog",
            description = "Proxies the iTunes Search API and normalises the response. "
                    + "Results are flagged with savedInLibrary so the UI knows what the "
                    + "caller has already saved.")
    public ResponseEntity<SearchResponse> search(
            @AuthenticationPrincipal AuthenticatedUser user,

            @RequestParam("query")
            @NotBlank(message = "query is required")
            @Size(min = 2, max = 200, message = "must be between 2 and 200 characters")
            String query,

            @RequestParam(value = "type", defaultValue = "album")
            String type,

            // Apple caps a single page at 200 results.
            @RequestParam(value = "limit", defaultValue = "24")
            @Min(value = 1, message = "must be at least 1")
            @Max(value = 200, message = "must be at most 200")
            int limit,

            @RequestParam(value = "offset", defaultValue = "0")
            @Min(value = 0, message = "must be zero or greater")
            int offset) {

        return ResponseEntity.ok(searchService.search(user.id(), query, type, limit, offset));
    }
}
