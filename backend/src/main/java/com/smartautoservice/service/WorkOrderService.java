package com.smartautoservice.service;

import com.smartautoservice.domain.entity.DiagnosticReport;
import com.smartautoservice.domain.entity.Invoice;
import com.smartautoservice.domain.entity.PartsInventory;
import com.smartautoservice.domain.entity.WorkOrderPart;
import com.smartautoservice.domain.repository.DiagnosticReportRepository;
import com.smartautoservice.domain.repository.InvoiceRepository;
import com.smartautoservice.domain.repository.PartsInventoryRepository;
import com.smartautoservice.domain.repository.WorkOrderPartRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Service
public class WorkOrderService {

    private final DiagnosticReportRepository reports;
    private final PartsInventoryRepository parts;
    private final WorkOrderPartRepository workOrderParts;
    private final InvoiceRepository invoices;

    public WorkOrderService(
            DiagnosticReportRepository reports,
            PartsInventoryRepository parts,
            WorkOrderPartRepository workOrderParts,
            InvoiceRepository invoices) {
        this.reports = reports;
        this.parts = parts;
        this.workOrderParts = workOrderParts;
        this.invoices = invoices;
    }

    @Transactional
    public AssignedPart assignPart(Long reportId, Long partId, int quantity) {
        if (quantity <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quantity must be greater than zero");
        }
        DiagnosticReport report = reports.findById(reportId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Diagnostic report not found"));
        PartsInventory part = parts.findByIdForUpdate(partId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Part not found"));
        if (part.getStockQty() < quantity) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Insufficient part stock");
        }

        BigDecimal lineTotal = part.getUnitPrice()
                .multiply(BigDecimal.valueOf(quantity))
                .setScale(2, RoundingMode.HALF_UP);
        part.setStockQty(part.getStockQty() - quantity);
        parts.save(part);

        WorkOrderPart entry = new WorkOrderPart();
        entry.setReport(report);
        entry.setPart(part);
        entry.setQuantity(quantity);
        entry.setLineTotal(lineTotal);
        workOrderParts.save(entry);

        BigDecimal partsCost = calculatePartsCost(reportId);
        invoices.findByAppointment_Id(report.getAppointment().getId()).ifPresent(invoice -> {
            invoice.setPartsCost(partsCost);
            invoice.setTotalAmount(invoice.getLaborCost().add(partsCost));
            invoices.save(invoice);
        });
        return new AssignedPart(
                entry.getId(), reportId, partId, part.getPartNumber(), part.getName(), quantity, lineTotal,
                partsCost, part.getStockQty());
    }

    @Transactional(readOnly = true)
    public BigDecimal calculatePartsCost(Long reportId) {
        return workOrderParts.findAllByReport_Id(reportId).stream()
                .map(WorkOrderPart::getLineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }

    public record AssignedPart(
            Long workOrderPartId,
            Long reportId,
            Long partId,
            String partNumber,
            String name,
            int quantity,
            BigDecimal lineTotal,
            BigDecimal partsCost,
            int remainingStock) {
    }
}
