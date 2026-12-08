package com.smartautoservice.api;

import com.smartautoservice.service.AiUsageTracker;
import com.smartautoservice.service.DiagnosticsService;
import com.smartautoservice.service.DiagnosticsService.DiagnosisResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;

@RestController
@RequestMapping("/api/diagnostics")
@PreAuthorize("hasAnyRole('ADMIN', 'MECHANIC')")
public class DiagnosticsController {

    private final DiagnosticsService diagnostics;

    public DiagnosticsController(DiagnosticsService diagnostics) {
        this.diagnostics = diagnostics;
    }

    @PostMapping("/ai-analyze/{appointmentId}")
    public DiagnosisResult analyze(
            @PathVariable Long appointmentId,
            @RequestBody(required = false) AnalyzeRequest request) {
            return diagnostics.analyze(
                    appointmentId,
                    request == null ? null : request.rawObdCodes(),
                    request == null ? null : request.symptoms());
    }

    @PostMapping("/command")
    public CommandResponse command(@Valid @RequestBody CommandRequest request) {
        return switch (request.command().trim().toLowerCase()) {
            case "/usage" -> new CommandResponse(request.command(), diagnostics.usage(), null);
            case "/summary" -> {
                if (request.reportId() == null) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "/summary requires reportId");
                }
                yield new CommandResponse(request.command(), null, diagnostics.summarize(request.reportId()));
            }
            default -> throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Supported commands are /summary and /usage");
        };
    }

    public record AnalyzeRequest(String rawObdCodes, String symptoms) {
    }

    public record CommandRequest(@NotBlank String command, Long reportId) {
    }

    public record CommandResponse(
            String command,
            AiUsageTracker.UsageSnapshot usage,
            String summary) {
    }
}
