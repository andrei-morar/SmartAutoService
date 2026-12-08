package com.smartautoservice.api;

import com.smartautoservice.api.AppointmentController.AppointmentChanged;
import com.smartautoservice.domain.entity.Appointment;
import com.smartautoservice.domain.entity.AppointmentStatus;
import com.smartautoservice.domain.entity.DiagnosticReport;
import com.smartautoservice.domain.entity.Invoice;
import com.smartautoservice.domain.entity.ServiceBay;
import com.smartautoservice.domain.repository.AppointmentRepository;
import com.smartautoservice.domain.repository.DiagnosticReportRepository;
import com.smartautoservice.domain.repository.InvoiceRepository;
import com.smartautoservice.domain.repository.ServiceBayRepository;
import com.smartautoservice.service.WorkOrderService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/appointments")
@PreAuthorize("hasAnyRole('ADMIN', 'MECHANIC')")
public class AppointmentWorkflowController {

    private final AppointmentRepository appointments;
    private final InvoiceRepository invoices;
    private final DiagnosticReportRepository reports;
    private final ServiceBayRepository bays;
    private final WorkOrderService workOrders;
    private final ApplicationEventPublisher events;

    public AppointmentWorkflowController(
            AppointmentRepository appointments,
            InvoiceRepository invoices,
            DiagnosticReportRepository reports,
            ServiceBayRepository bays,
            WorkOrderService workOrders,
            ApplicationEventPublisher events) {
        this.appointments = appointments;
        this.invoices = invoices;
        this.reports = reports;
        this.bays = bays;
        this.workOrders = workOrders;
        this.events = events;
    }

    @PostMapping("/{id}/finalize")
    @Transactional
    public InvoiceView finalizeAppointment(
            @PathVariable Long id,
            @RequestBody(required = false) @Valid FinalizeRequest request) {
        Appointment appointment = appointments.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Appointment not found"));
        AppointmentStatus oldStatus = appointment.getStatus();

        Invoice invoice = invoices.findByAppointment_Id(id).orElse(null);
        if (invoice == null) {
            DiagnosticReport report = reports.findByAppointment_Id(id).orElse(null);
            if (request != null && request.parts() != null && !request.parts().isEmpty()) {
                if (report == null) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "A diagnostic report is required before assigning parts");
                }
                for (PartLine part : request.parts()) {
                    workOrders.assignPart(report.getId(), part.partId(), part.quantity());
                }
            }
            BigDecimal partsCost = report == null ? BigDecimal.ZERO.setScale(2)
                    : workOrders.calculatePartsCost(report.getId());
            BigDecimal laborCost = request == null || request.laborCost() == null
                    ? BigDecimal.ZERO.setScale(2)
                    : request.laborCost();
            invoice = new Invoice();
            invoice.setAppointment(appointment);
            invoice.setLaborCost(laborCost);
            invoice.setPartsCost(partsCost);
            invoice.setTotalAmount(laborCost.add(partsCost));
            invoice.setPaymentStatus("UNPAID");
            invoice.setIssuedAt(LocalDateTime.now());
            invoice = invoices.save(invoice);
        }

        appointment.setStatus(AppointmentStatus.COMPLETED);
        appointments.save(appointment);
        ServiceBay bay = appointment.getBay();
        if (bay != null) {
            bay.setOccupied(false);
            bays.save(bay);
        }
        if (oldStatus != AppointmentStatus.COMPLETED) {
            events.publishEvent(new AppointmentChanged(id, AppointmentStatus.COMPLETED));
        }
        return new InvoiceView(
                invoice.getId(),
                id,
                invoice.getLaborCost(),
                invoice.getPartsCost(),
                invoice.getTotalAmount(),
                invoice.getPaymentStatus(),
                invoice.getIssuedAt());
    }

    public record FinalizeRequest(
            @DecimalMin("0.00") BigDecimal laborCost,
            List<@Valid PartLine> parts) {
    }

    public record PartLine(@NotNull @Positive Long partId, @NotNull @Positive Integer quantity) {
    }

    public record InvoiceView(
            Long id,
            Long appointmentId,
            BigDecimal laborCost,
            BigDecimal partsCost,
            BigDecimal totalAmount,
            String paymentStatus,
            LocalDateTime issuedAt) {
    }
}
