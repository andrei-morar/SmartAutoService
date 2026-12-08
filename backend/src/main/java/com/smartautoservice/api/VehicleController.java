package com.smartautoservice.api;

import com.smartautoservice.domain.entity.User;
import com.smartautoservice.domain.entity.Vehicle;
import com.smartautoservice.domain.repository.AppointmentRepository;
import com.smartautoservice.domain.repository.UserRepository;
import com.smartautoservice.domain.repository.VehicleRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/vehicles")
@Transactional
public class VehicleController {

    private final VehicleRepository vehicles;
    private final UserRepository users;
    private final AppointmentRepository appointments;

    public VehicleController(
            VehicleRepository vehicles,
            UserRepository users,
            AppointmentRepository appointments) {
        this.vehicles = vehicles;
        this.users = users;
        this.appointments = appointments;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MECHANIC')")
    public List<VehicleView> list() {
        return vehicles.findAll().stream().map(VehicleController::toView).toList();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MECHANIC')")
    public VehicleView get(@PathVariable Long id) {
        return toView(findById(id));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MECHANIC')")
    @ResponseStatus(HttpStatus.CREATED)
    public VehicleView create(@Valid @RequestBody VehiclePayload payload) {
        if (vehicles.existsByVin(normalizeVin(payload.vin()))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "VIN already exists");
        }
        Vehicle vehicle = new Vehicle();
        apply(payload, vehicle);
        return toView(vehicles.save(vehicle));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MECHANIC')")
    public VehicleView update(@PathVariable Long id, @Valid @RequestBody VehiclePayload payload) {
        Vehicle vehicle = findById(id);
        if (vehicles.existsByVinAndIdNot(normalizeVin(payload.vin()), id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "VIN already exists");
        }
        apply(payload, vehicle);
        return toView(vehicles.save(vehicle));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MECHANIC')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        if (appointments.existsByVehicle_Id(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Vehicle has appointments and cannot be deleted");
        }
        vehicles.delete(findById(id));
    }

    @GetMapping("/mine")
    @PreAuthorize("hasRole('CLIENT')")
    public List<VehicleView> listMine(Authentication authentication) {
        User owner = findUser(authentication);
        return vehicles.findAllByOwner_Id(owner.getId()).stream().map(VehicleController::toView).toList();
    }

    @PostMapping("/mine")
    @PreAuthorize("hasRole('CLIENT')")
    @ResponseStatus(HttpStatus.CREATED)
    public VehicleView createMine(
            @Valid @RequestBody VehicleDetailsPayload payload,
            Authentication authentication) {
        User owner = findUser(authentication);
        if (vehicles.existsByVin(normalizeVin(payload.vin()))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "VIN already exists");
        }
        Vehicle vehicle = new Vehicle();
        apply(payload, vehicle);
        vehicle.setOwner(owner);
        return toView(vehicles.save(vehicle));
    }

    @PutMapping("/mine/{id}")
    @PreAuthorize("hasRole('CLIENT')")
    public VehicleView updateMine(
            @PathVariable Long id,
            @Valid @RequestBody VehicleDetailsPayload payload,
            Authentication authentication) {
        User owner = findUser(authentication);
        Vehicle vehicle = findOwnedVehicle(id, owner);
        if (vehicles.existsByVinAndIdNot(normalizeVin(payload.vin()), id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "VIN already exists");
        }
        apply(payload, vehicle);
        return toView(vehicles.save(vehicle));
    }

    @DeleteMapping("/mine/{id}")
    @PreAuthorize("hasRole('CLIENT')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteMine(@PathVariable Long id, Authentication authentication) {
        User owner = findUser(authentication);
        Vehicle vehicle = findOwnedVehicle(id, owner);
        if (appointments.existsByVehicle_Id(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Vehicle has appointments and cannot be deleted");
        }
        vehicles.delete(vehicle);
    }

    private Vehicle findById(Long id) {
        return vehicles.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Vehicle not found"));
    }

    private Vehicle findOwnedVehicle(Long id, User owner) {
        return vehicles.findByIdAndOwner_Id(id, owner.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Vehicle not found"));
    }

    private User findUser(Authentication authentication) {
        return users.findByEmailIgnoreCase(authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account no longer exists"));
    }

    private static VehicleView toView(Vehicle vehicle) {
        return new VehicleView(
                vehicle.getId(),
                vehicle.getOwner().getId(),
                vehicle.getOwner().getFullName(),
                vehicle.getVin(),
                vehicle.getMake(),
                vehicle.getModel(),
                vehicle.getYear(),
                vehicle.getEngineCode(),
                vehicle.getMileage());
    }

    private void apply(VehiclePayload payload, Vehicle vehicle) {
        User owner = users.findById(payload.ownerId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Vehicle owner not found"));
        vehicle.setOwner(owner);
        vehicle.setVin(normalizeVin(payload.vin()));
        vehicle.setMake(payload.make());
        vehicle.setModel(payload.model());
        vehicle.setYear(payload.year());
        vehicle.setEngineCode(payload.engineCode());
        vehicle.setMileage(payload.mileage());
    }

    private static void apply(VehicleDetailsPayload payload, Vehicle vehicle) {
        vehicle.setVin(normalizeVin(payload.vin()));
        vehicle.setMake(payload.make().trim());
        vehicle.setModel(payload.model().trim());
        vehicle.setYear(payload.year());
        vehicle.setEngineCode(payload.engineCode());
        vehicle.setMileage(payload.mileage());
    }

    private static String normalizeVin(String vin) {
        return vin.trim().toUpperCase(java.util.Locale.ROOT);
    }

    public record VehiclePayload(
            @NotNull Long ownerId,
            @NotBlank String vin,
            @NotBlank String make,
            @NotBlank String model,
            @NotNull @Min(1886) Integer year,
            String engineCode,
            @NotNull @PositiveOrZero Integer mileage) {
    }

    public record VehicleDetailsPayload(
            @NotBlank String vin,
            @NotBlank String make,
            @NotBlank String model,
            @NotNull @Min(1886) Integer year,
            String engineCode,
            @NotNull @PositiveOrZero Integer mileage) {
    }

    public record VehicleView(
            Long id,
            Long ownerId,
            String ownerName,
            String vin,
            String make,
            String model,
            Integer year,
            String engineCode,
            Integer mileage) {
    }
}
