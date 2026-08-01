package com.ledgercfo.musicinsights.ai;

import com.ledgercfo.musicinsights.ai.dto.AiDtos.AiStatusResponse;
import com.ledgercfo.musicinsights.ai.dto.AiDtos.InsightsResponse;
import com.ledgercfo.musicinsights.ai.dto.AiDtos.NlQueryRequest;
import com.ledgercfo.musicinsights.ai.dto.AiDtos.NlQueryResponse;
import com.ledgercfo.musicinsights.auth.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ai")
@Tag(name = "AI")
public class AiController {

    private final AiService aiService;

    public AiController(AiService aiService) {
        this.aiService = aiService;
    }

    @PostMapping("/query")
    @Operation(summary = "Ask a natural-language question about your library",
            description = "The model translates the question into a validated structured "
                    + "filter, which is executed against the caller's own rows. Returns "
                    + "the matching albums, a plain-English restatement of the filter that "
                    + "ran, and a grounded narrative answer.")
    public ResponseEntity<NlQueryResponse> query(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody NlQueryRequest request) {
        return ResponseEntity.ok(aiService.ask(user.id(), request.question()));
    }

    @GetMapping("/insights")
    @Operation(summary = "AI-written trend summary of the caller's library")
    public ResponseEntity<InsightsResponse> insights(
            @AuthenticationPrincipal AuthenticatedUser user) {
        return ResponseEntity.ok(aiService.insights(user.id()));
    }

    @GetMapping("/status")
    @Operation(summary = "Whether a live LLM is configured, and which model",
            description = "Lets the UI show up front that answers will come from the "
                    + "rule-based fallback rather than the model.")
    public ResponseEntity<AiStatusResponse> status() {
        return ResponseEntity.ok(aiService.status());
    }
}
