package com.smartautoservice.api;

import com.smartautoservice.domain.repository.DtcCatalogRepository;
import com.smartautoservice.domain.repository.InvoiceRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/analytics")
@PreAuthorize("hasRole('ADMIN')")
public class AnalyticsController {

    private final DtcCatalogRepository dtcCatalog;
    private final InvoiceRepository invoices;

    public AnalyticsController(DtcCatalogRepository dtcCatalog, InvoiceRepository invoices) {
        this.dtcCatalog = dtcCatalog;
        this.invoices = invoices;
    }

    @GetMapping("/top-faults")
    public TopFaultsResponse topFaults() {
        List<TopFaultView> frequentFaults = dtcCatalog.findTopFaults().stream()
                .map(fault -> new TopFaultView(
                        fault.getCode(), fault.getDescription(), fault.getOccurrenceCount()))
                .toList();
        List<AverageCostByMake> averageCosts = invoices.findAverageRepairCostByMake().stream()
                .map(cost -> new AverageCostByMake(cost.getMake(), cost.getAverageRepairCost()))
                .toList();
        return new TopFaultsResponse(frequentFaults, averageCosts);
    }

    public record TopFaultView(String code, String description, Long occurrenceCount) {
    }

    public record AverageCostByMake(String make, BigDecimal averageRepairCost) {
    }

    public record TopFaultsResponse(
            List<TopFaultView> topFaults,
            List<AverageCostByMake> averageRepairCostByMake) {
    }
}
