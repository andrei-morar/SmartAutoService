package com.smartautoservice.api;

import com.smartautoservice.service.DiagnosticsService;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class DiagnosticsControllerTest {

    @Test
    void analyzePassesSymptomsAndRawCodesToDiagnosticsService() {
        DiagnosticsService diagnostics = mock(DiagnosticsService.class);
        DiagnosticsController controller = new DiagnosticsController(diagnostics);

        controller.analyze(
                17L,
                new DiagnosticsController.AnalyzeRequest("P0301, P0420", "Rough idle and warning light"));

        verify(diagnostics).analyze(17L, "P0301, P0420", "Rough idle and warning light");
    }
}
