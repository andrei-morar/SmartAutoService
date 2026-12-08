package com.smartautoservice.api;

import com.smartautoservice.domain.entity.Invoice;
import com.smartautoservice.domain.entity.User;
import com.smartautoservice.domain.repository.InvoiceRepository;
import com.smartautoservice.domain.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/invoices")
@PreAuthorize("hasAnyRole('ADMIN', 'MECHANIC')")
public class InvoiceController {

    private final InvoiceRepository invoices;
    private final UserRepository users;

    public InvoiceController(InvoiceRepository invoices, UserRepository users) {
        this.invoices = invoices;
        this.users = users;
    }

    @GetMapping
    public List<InvoiceView> list() {
        return invoices.findAll().stream().map(InvoiceController::toView).toList();
    }

    @GetMapping("/{id}")
    public InvoiceView get(@PathVariable Long id) {
        Invoice invoice = invoices.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Invoice not found"));
        return toView(invoice);
    }

    @GetMapping("/mine")
    @PreAuthorize("hasRole('CLIENT')")
    public List<InvoiceView> listMine(Authentication authentication) {
        User owner = users.findByEmailIgnoreCase(authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account no longer exists"));
        return invoices.findAllByAppointment_Vehicle_Owner_Id(owner.getId())
                .stream().map(InvoiceController::toView).toList();
    }

    private static InvoiceView toView(Invoice invoice) {
        return new InvoiceView(
                invoice.getId(),
                invoice.getAppointment().getId(),
                invoice.getLaborCost(),
                invoice.getPartsCost(),
                invoice.getTotalAmount(),
                invoice.getPaymentStatus(),
                invoice.getIssuedAt());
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
