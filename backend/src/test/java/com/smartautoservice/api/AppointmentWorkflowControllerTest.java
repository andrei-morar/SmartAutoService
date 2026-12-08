package com.smartautoservice.api;

import com.smartautoservice.domain.entity.Appointment;
import com.smartautoservice.domain.entity.AppointmentStatus;
import com.smartautoservice.domain.entity.DiagnosticReport;
import com.smartautoservice.domain.entity.Invoice;
import com.smartautoservice.domain.repository.AppointmentRepository;
import com.smartautoservice.domain.repository.DiagnosticReportRepository;
import com.smartautoservice.domain.repository.InvoiceRepository;
import com.smartautoservice.domain.repository.ServiceBayRepository;
import com.smartautoservice.service.WorkOrderService;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AppointmentWorkflowControllerTest {

    @Test
    void finalizePersistsEstimateAndAssignsPartsOnlyOnce() {
        AppointmentRepository appointments = mock(AppointmentRepository.class);
        InvoiceRepository invoices = mock(InvoiceRepository.class);
        DiagnosticReportRepository reports = mock(DiagnosticReportRepository.class);
        ServiceBayRepository bays = mock(ServiceBayRepository.class);
        WorkOrderService workOrders = mock(WorkOrderService.class);
        ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
        Appointment appointment = new Appointment();
        appointment.setStatus(AppointmentStatus.IN_REPAIR);
        DiagnosticReport report = new DiagnosticReport();
        report.setId(42L);
        AtomicReference<Invoice> savedInvoice = new AtomicReference<>();

        when(appointments.findById(12L)).thenReturn(Optional.of(appointment));
        when(invoices.findByAppointment_Id(12L))
                .thenAnswer(ignored -> Optional.ofNullable(savedInvoice.get()));
        when(invoices.save(any(Invoice.class))).thenAnswer(invocation -> {
            Invoice invoice = invocation.getArgument(0);
            invoice.setId(5L);
            savedInvoice.set(invoice);
            return invoice;
        });
        when(reports.findByAppointment_Id(12L)).thenReturn(Optional.of(report));
        when(workOrders.calculatePartsCost(42L)).thenReturn(new BigDecimal("24.50"));

        AppointmentWorkflowController controller = new AppointmentWorkflowController(
                appointments, invoices, reports, bays, workOrders, events);
        AppointmentWorkflowController.FinalizeRequest request =
                new AppointmentWorkflowController.FinalizeRequest(
                        new BigDecimal("125.00"),
                        List.of(new AppointmentWorkflowController.PartLine(8L, 2)));

        AppointmentWorkflowController.InvoiceView result = controller.finalizeAppointment(12L, request);
        controller.finalizeAppointment(12L, request);

        assertEquals(new BigDecimal("125.00"), result.laborCost());
        assertEquals(new BigDecimal("24.50"), result.partsCost());
        assertEquals(new BigDecimal("149.50"), result.totalAmount());
        assertEquals(AppointmentStatus.COMPLETED, appointment.getStatus());
        verify(workOrders, times(1)).assignPart(42L, 8L, 2);
    }
}
