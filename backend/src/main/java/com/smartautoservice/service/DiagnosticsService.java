package com.smartautoservice.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartautoservice.api.AppointmentController.AppointmentChanged;
import com.smartautoservice.domain.entity.Appointment;
import com.smartautoservice.domain.entity.AppointmentStatus;
import com.smartautoservice.domain.entity.DiagnosticReport;
import com.smartautoservice.domain.entity.DtcCatalog;
import com.smartautoservice.domain.repository.AppointmentRepository;
import com.smartautoservice.domain.repository.DiagnosticReportRepository;
import com.smartautoservice.domain.repository.DtcCatalogRepository;
import com.smartautoservice.service.OllamaClient.OllamaResult;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Arrays;
import java.util.List;

@Service
public class DiagnosticsService {

    private final AppointmentRepository appointments;
    private final DiagnosticReportRepository reports;
    private final DtcCatalogRepository dtcCatalog;
    private final OllamaClient ollama;
    private final AiUsageTracker usageTracker;
    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher events;

    public DiagnosticsService(
            AppointmentRepository appointments,
            DiagnosticReportRepository reports,
            DtcCatalogRepository dtcCatalog,
            OllamaClient ollama,
            AiUsageTracker usageTracker,
            ObjectMapper objectMapper,
            ApplicationEventPublisher events) {
        this.appointments = appointments;
        this.reports = reports;
        this.dtcCatalog = dtcCatalog;
        this.ollama = ollama;
        this.usageTracker = usageTracker;
        this.objectMapper = objectMapper;
        this.events = events;
    }

    @Transactional
    public DiagnosisResult analyze(Long appointmentId, String suppliedCodes, String suppliedSymptoms) {
        Appointment appointment = appointments.findById(appointmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Appointment not found"));
        DiagnosticReport report = reports.findByAppointment_Id(appointmentId)
                .orElseGet(() -> {
                    DiagnosticReport newReport = new DiagnosticReport();
                    newReport.setAppointment(appointment);
                    return newReport;
                });
        if (suppliedCodes != null && !suppliedCodes.isBlank()) {
            report.setRawObdCodes(normalizeCodes(suppliedCodes));
        }
        String rawCodes = report.getRawObdCodes() == null ? "" : report.getRawObdCodes();
        String symptoms = suppliedSymptoms == null || suppliedSymptoms.isBlank()
                ? appointment.getClientSymptoms()
                : suppliedSymptoms.trim();
        List<String> codes = parseCodes(rawCodes);
        List<String> codeDescriptions = (codes.isEmpty() ? List.<DtcCatalog>of() : dtcCatalog.findAllByCodeIn(codes)).stream()
                .map(dtc -> dtc.getCode() + ": " + dtc.getStandardDescription()
                        + " (severity " + dtc.getSeverity() + ")")
                .toList();

        String vehicleDetails = String.format(
                "%s %s (%d), engine %s, mileage %d km",
                appointment.getVehicle().getMake(),
                appointment.getVehicle().getModel(),
                appointment.getVehicle().getYear(),
                appointment.getVehicle().getEngineCode() == null ? "unknown" : appointment.getVehicle().getEngineCode(),
                appointment.getVehicle().getMileage());
        String prompt = """
                You are a cautious automotive diagnostic assistant. Treat your output as hypotheses for a qualified mechanic, not a confirmed diagnosis.
                Use the vehicle details, client symptoms, OBD-II codes and catalog descriptions below.
                Return only valid JSON with exactly these string-array fields: probableCauses, recommendedChecks, suggestedParts.
                Include a brief safety warning in recommendedChecks where appropriate. Do not invent certainty.

                Vehicle: %s
                Client symptoms: %s
                OBD-II codes: %s
                Catalog descriptions: %s
                """.formatted(
                vehicleDetails,
                symptoms,
                codes.isEmpty() ? "None supplied" : String.join(", ", codes),
                codeDescriptions.isEmpty() ? "No catalog matches" : String.join("; ", codeDescriptions));

        OllamaResult generated = ollama.generate(prompt);
        AiDiagnosis response = parseDiagnosis(generated.text());
        report.setAiProbableCauses(toJson(response.probableCauses()));
        report.setAiRecommendedChecks(toJson(response.recommendedChecks()));
        report.setAiSuggestedParts(toJson(response.suggestedParts()));
        DiagnosticReport saved = reports.save(report);

        AppointmentStatus oldStatus = appointment.getStatus();
        appointment.setStatus(AppointmentStatus.IN_DIAGNOSIS);
        appointments.save(appointment);
        usageTracker.recordDiagnosis(generated);
        if (oldStatus != AppointmentStatus.IN_DIAGNOSIS) {
            events.publishEvent(new AppointmentChanged(appointmentId, AppointmentStatus.IN_DIAGNOSIS));
        }
        events.publishEvent(new ServiceNotificationListener.DiagnosisReady(appointmentId, saved.getId()));

        return new DiagnosisResult(
                saved.getId(),
                appointmentId,
                codes,
                response.probableCauses(),
                response.recommendedChecks(),
                response.suggestedParts(),
                generated.latencyMillis(),
                generated.totalTokens());
    }

    public String summarize(Long reportId) {
        DiagnosticReport report = reports.findById(reportId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Diagnostic report not found"));
        OllamaResult result = ollama.generate("""
                Rewrite this technician report as a short, plain-language update for the vehicle owner.
                Explain uncertainty, avoid promising repairs or outcomes, and mention the next recommended checks.
                Report:
                Probable causes: %s
                Recommended checks: %s
                Suggested parts: %s
                Mechanic notes: %s
                """.formatted(
                valueOrNone(report.getAiProbableCauses()),
                valueOrNone(report.getAiRecommendedChecks()),
                valueOrNone(report.getAiSuggestedParts()),
                valueOrNone(report.getMechanicVerifiedNotes())));
        usageTracker.recordAuxiliaryGeneration(result);
        return result.text();
    }

    public AiUsageTracker.UsageSnapshot usage() {
        return usageTracker.snapshot();
    }

    private AiDiagnosis parseDiagnosis(String response) {
        String json = response.trim();
        if (json.startsWith("```")) {
            int firstLine = json.indexOf('\n');
            int lastFence = json.lastIndexOf("```");
            if (firstLine >= 0 && lastFence > firstLine) {
                json = json.substring(firstLine + 1, lastFence).trim();
            }
        }
        try {
            AiDiagnosis parsed = objectMapper.readValue(json, AiDiagnosis.class);
            if (parsed.probableCauses() == null
                    || parsed.recommendedChecks() == null
                    || parsed.suggestedParts() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                        "Ollama response is missing required diagnosis fields");
            }
            return parsed;
        } catch (JsonProcessingException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Ollama returned invalid diagnosis JSON", exception);
        }
    }

    private String toJson(List<String> values) {
        try {
            return objectMapper.writeValueAsString(values);
        } catch (JsonProcessingException exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Could not serialize diagnosis result", exception);
        }
    }

    private static String normalizeCodes(String rawCodes) {
        return String.join(",", parseCodes(rawCodes));
    }

    private static List<String> parseCodes(String rawCodes) {
        if (rawCodes == null || rawCodes.isBlank()) {
            return List.of();
        }
        return Arrays.stream(rawCodes.toUpperCase().split("[,\\s]+"))
                .map(String::trim)
                .filter(code -> !code.isEmpty())
                .distinct()
                .toList();
    }

    private static String valueOrNone(String value) {
        return value == null || value.isBlank() ? "None recorded" : value;
    }

    private record AiDiagnosis(
            List<String> probableCauses,
            List<String> recommendedChecks,
            List<String> suggestedParts) {
    }

    public record DiagnosisResult(
            Long reportId,
            Long appointmentId,
            List<String> obdCodes,
            List<String> probableCauses,
            List<String> recommendedChecks,
            List<String> suggestedParts,
            long latencyMillis,
            long tokensConsumed) {
    }
}
