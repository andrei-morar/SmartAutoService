package com.smartautoservice.api;

import com.smartautoservice.domain.entity.ServiceBay;
import com.smartautoservice.domain.repository.AppointmentRepository;
import com.smartautoservice.domain.repository.ServiceBayRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/service-bays")
@PreAuthorize("hasAnyRole('ADMIN', 'MECHANIC')")
public class ServiceBayController {

    private final ServiceBayRepository bays;
    private final AppointmentRepository appointments;

    public ServiceBayController(ServiceBayRepository bays, AppointmentRepository appointments) {
        this.bays = bays;
        this.appointments = appointments;
    }

    @GetMapping
    public List<ServiceBay> list() {
        return bays.findAll();
    }

    @GetMapping("/{id}")
    public ServiceBay get(@PathVariable Long id) {
        return findById(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ServiceBay create(@Valid @RequestBody BayPayload payload) {
        if (bays.existsByBayCode(payload.bayCode())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Bay code already exists");
        }
        ServiceBay bay = new ServiceBay();
        apply(payload, bay);
        return bays.save(bay);
    }

    @PutMapping("/{id}")
    public ServiceBay update(@PathVariable Long id, @Valid @RequestBody BayPayload payload) {
        ServiceBay bay = findById(id);
        if (bays.existsByBayCodeAndIdNot(payload.bayCode(), id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Bay code already exists");
        }
        apply(payload, bay);
        return bays.save(bay);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        if (appointments.existsByBay_Id(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Bay has appointments and cannot be deleted");
        }
        bays.delete(findById(id));
    }

    private ServiceBay findById(Long id) {
        return bays.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Service bay not found"));
    }

    private void apply(BayPayload payload, ServiceBay bay) {
        bay.setBayCode(payload.bayCode());
        bay.setSpecialization(payload.specialization());
        bay.setOccupied(payload.occupied());
    }

    public record BayPayload(@NotBlank String bayCode, String specialization, boolean occupied) {
    }
}
