package com.ulo.lifecycle;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/integrations/hr/events")
@Tag(name = "HR Event Ingestion", description = "HMAC-authenticated HR lifecycle event webhook and inspection")
public class HrWebhookController {

    private final HrEventProperties hrEventProperties;
    private final HrEventOrchestrationService orchestrationService;

    public HrWebhookController(HrEventProperties hrEventProperties,
                               HrEventOrchestrationService orchestrationService) {
        this.hrEventProperties = hrEventProperties;
        this.orchestrationService = orchestrationService;
    }

    @PostMapping
    @Operation(summary = "Ingest HMAC-authenticated HR lifecycle event")
    public ResponseEntity<?> ingestEvent(
            @RequestHeader(value = "X-ULO-Timestamp", required = false) String timestampHeader,
            @RequestHeader(value = "X-ULO-Signature", required = false) String signatureHeader,
            @RequestBody(required = false) byte[] rawBody
    ) {
        var verification = HrWebhookSignatureVerifier.verify(
                hrEventProperties.getHmacSecret(),
                timestampHeader,
                signatureHeader,
                rawBody,
                hrEventProperties.getReplayWindowSeconds(),
                Instant.now()
        );
        if (!verification.valid()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of(
                            "type", "about:blank",
                            "title", "Unauthorized",
                            "status", 401,
                            "detail", verification.reason()
                    ));
        }

        HrEventOrchestrationService.HrWebhookResult result = orchestrationService.processWebhookEvent(rawBody);
        if ("MALFORMED_JSON".equals(result.status()) || "MISSING_FIELDS".equals(result.status())) {
            return ResponseEntity.badRequest().body(result);
        }
        return ResponseEntity.ok(result);
    }

    @GetMapping
    @PreAuthorize("hasRole('HR_ADMIN')")
    @Operation(summary = "List recent HR lifecycle events (HR_ADMIN only)")
    public List<HrEvent> listRecentEvents() {
        return orchestrationService.listRecentEvents();
    }
}
