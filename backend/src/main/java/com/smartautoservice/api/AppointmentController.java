package com.smartautoservice.api;

import com.smartautoservice.domain.entity.Appointment;
import com.smartautoservice.domain.entity.AppointmentStatus;
import com.smartautoservice.domain.entity.DiagnosticReport;
import com.smartautoservice.domain.entity.ServiceBay;
import com.smartautoservice.domain.entity.User;
import com.smartautoservice.domain.entity.UserRole;
import com.smartautoservice.domain.entity.Vehicle;
import com.smartautoservice.domain.repository.AppointmentRepository;
import com.smartautoservice.domain.repository.DiagnosticReportRepository;
import com.smartautoservice.domain.repository.InvoiceRepository;
import com.smartautoservice.domain.repository.ServiceBayRepository;
import com.smartautoservice.domain.repository.UserRepository;
import com.smartautoservice.domain.repository.VehicleRepository;
import com.smartautoservice.domain.repository.WorkOrderPartRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/appointments")
@Transactional
public class AppointmentController {

    private final AppointmentRepository appointments;
    private final VehicleRepository vehicles;
    private final UserRepository users;
    private final ServiceBayRepository bays;
    private final DiagnosticReportRepository reports;
    private final InvoiceRepository invoices;
    private final WorkOrderPartRepository workOrderParts;
    private final ApplicationEventPublisher events;

    public AppointmentController(
            AppointmentRepository appointments,
            VehicleRepository vehicles,
            UserRepository users,
            ServiceBayRepository bays,
            DiagnosticReportRepository reports,
            InvoiceRepository invoices,
            WorkOrderPartRepository workOrderParts,
            ApplicationEventPublisher events) {
        this.appointments = appointments;
        this.vehicles = vehicles;
        this.users = users;
        this.bays = bays;
        this.reports = reports;
        this.invoices = invoices;
        this.workOrderParts = workOrderParts;
        this.events = events;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MECHANIC')")
    public List<AppointmentView> list() {
        return appointments.findAll().stream().map(this::toView).toList();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MECHANIC')")
    public AppointmentView get(@PathVariable Long id) {
        return toView(findById(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AppointmentView create(
            @Valid @RequestBody AppointmentPayload payload,
            Authentication authentication) {
        Appointment appointment = new Appointment();
        User actor = users.findByEmailIgnoreCase(authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account no longer exists"));
        if (actor.getRole() == UserRole.CLIENT) {
            if (payload.mechanicId() != null || payload.bayId() != null || payload.status() != null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Clients may only submit vehicle, schedule, symptoms, and OBD codes");
            }
            applyClientRequest(payload, appointment, actor);
        } else if (actor.getRole() == UserRole.ADMIN || actor.getRole() == UserRole.MECHANIC) {
            apply(payload, appointment, true);
        } else {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This account cannot create appointments");
        }
        Appointment saved = appointments.save(appointment);

        DiagnosticReport report = new DiagnosticReport();
        report.setAppointment(saved);
        report.setRawObdCodes(normalizeCodes(payload.rawObdCodes()));
        reports.save(report);

        events.publishEvent(new AppointmentChanged(saved.getId(), saved.getStatus()));
        return toView(saved);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MECHANIC')")
    public AppointmentView update(@PathVariable Long id, @Valid @RequestBody AppointmentPayload payload) {
        Appointment appointment = findById(id);
        AppointmentStatus oldStatus = appointment.getStatus();
        apply(payload, appointment, false);
        Appointment saved = appointments.save(appointment);
        if (payload.rawObdCodes() != null) {
            DiagnosticReport report = reports.findByAppointment_Id(id).orElseGet(() -> {
                DiagnosticReport newReport = new DiagnosticReport();
                newReport.setAppointment(saved);
                return newReport;
            });
            report.setRawObdCodes(normalizeCodes(payload.rawObdCodes()));
            reports.save(report);
        }
        if (saved.getStatus() != oldStatus) {
            events.publishEvent(new AppointmentChanged(saved.getId(), saved.getStatus()));
        }
        return toView(saved);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MECHANIC')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        DiagnosticReport report = reports.findByAppointment_Id(id).orElse(null);
        if (invoices.existsByAppointment_Id(id)
                || (report != null && workOrderParts.existsByReport_Id(report.getId()))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Appointment has invoiced or assigned work-order records");
        }
        if (report != null) {
            reports.delete(report);
        }
        appointments.delete(findById(id));
    }

    @GetMapping("/available-slots")
    public AvailableSlots availableSlots(
            @RequestParam LocalDate date,
            @RequestParam(required = false) String specialization) {
        LocalDateTime start = date.atStartOfDay();
        LocalDateTime end = date.plusDays(1).atStartOfDay();
        List<SlotMechanic> availableMechanics = users
                .findAvailableMechanics(UserRole.MECHANIC, start, end)
                .stream()
                .map(user -> new SlotMechanic(user.getId(), user.getFullName()))
                .toList();
        List<SlotBay> availableBays = bays
                .findAvailableBays(specialization, start, end)
                .stream()
                .map(bay -> new SlotBay(bay.getId(), bay.getBayCode(), bay.getSpecialization()))
                .toList();
        return new AvailableSlots(date, specialization, availableMechanics, availableBays);
    }

    @GetMapping("/mine")
    @PreAuthorize("hasRole('CLIENT')")
    public List<AppointmentView> listMine(Authentication authentication) {
        User owner = users.findByEmailIgnoreCase(authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account no longer exists"));
        return appointments.findAllByVehicle_Owner_Id(owner.getId()).stream().map(this::toView).toList();
    }

    private void applyClientRequest(AppointmentPayload payload, Appointment appointment, User owner) {
        Vehicle vehicle = vehicles.findById(payload.vehicleId())
                .filter(candidate -> candidate.getOwner().getId().equals(owner.getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Vehicle not found"));
        appointment.setVehicle(vehicle);
        appointment.setScheduledAt(payload.scheduledAt());
        appointment.setClientSymptoms(payload.clientSymptoms());
        appointment.setStatus(AppointmentStatus.PENDING);
    }

    private Appointment findById(Long id) {
        return appointments.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Appointment not found"));
    }

    private void apply(AppointmentPayload payload, Appointment appointment, boolean creating) {
        Vehicle vehicle = vehicles.findById(payload.vehicleId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Vehicle not found"));
        appointment.setVehicle(vehicle);
        appointment.setMechanic(payload.mechanicId() == null ? null : users.findById(payload.mechanicId())
                .filter(user -> user.getRole() == UserRole.MECHANIC)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Mechanic not found")));
        appointment.setBay(payload.bayId() == null ? null : bays.findById(payload.bayId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Service bay not found")));
        appointment.setScheduledAt(payload.scheduledAt());
        appointment.setClientSymptoms(payload.clientSymptoms());
        if (payload.status() != null) {
            appointment.setStatus(payload.status());
        } else if (creating) {
            appointment.setStatus(AppointmentStatus.PENDING);
        }
    }

    private AppointmentView toView(Appointment appointment) {
        String rawCodes = reports.findByAppointment_Id(appointment.getId())
                .map(DiagnosticReport::getRawObdCodes)
                .orElse("");
        return new AppointmentView(
                appointment.getId(),
                appointment.getVehicle().getId(),
                appointment.getVehicle().getMake(),
                appointment.getVehicle().getModel(),
                appointment.getMechanic() == null ? null : appointment.getMechanic().getId(),
                appointment.getMechanic() == null ? null : appointment.getMechanic().getFullName(),
                appointment.getBay() == null ? null : appointment.getBay().getId(),
                appointment.getScheduledAt(),
                appointment.getStatus(),
                appointment.getClientSymptoms(),
                rawCodes);
    }

    private static String normalizeCodes(String codes) {
        if (codes == null || codes.isBlank()) {
            return "";
        }
        return String.join(",", codes.toUpperCase().replace('\n', ',').split("[,\\s]+"));
    }

    public record AppointmentPayload(
            @NotNull Long vehicleId,
            Long mechanicId,
            Long bayId,
            @NotNull LocalDateTime scheduledAt,
            AppointmentStatus status,
            @NotBlank String clientSymptoms,
            String rawObdCodes) {
    }

    public record AppointmentView(
            Long id,
            Long vehicleId,
            String vehicleMake,
            String vehicleModel,
            Long mechanicId,
            String mechanicName,
            Long bayId,
            LocalDateTime scheduledAt,
            AppointmentStatus status,
            String clientSymptoms,
            String rawObdCodes) {
    }

    public record SlotMechanic(Long id, String fullName) {
    }

    public record SlotBay(Long id, String bayCode, String specialization) {
    }

    public record AvailableSlots(
            LocalDate date,
            String specialization,
            List<SlotMechanic> mechanics,
            List<SlotBay> bays) {
    }

    public record AppointmentChanged(Long appointmentId, AppointmentStatus status) {
    }
}
