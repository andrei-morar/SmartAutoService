package com.smartautoservice.api;

import com.smartautoservice.domain.entity.User;
import com.smartautoservice.domain.entity.UserRole;
import com.smartautoservice.domain.repository.AppointmentRepository;
import com.smartautoservice.domain.repository.UserRepository;
import com.smartautoservice.domain.repository.VehicleRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;

@RestController
@RequestMapping("/api/users")
@PreAuthorize("hasRole('ADMIN')")
public class UserController {

    private final UserRepository users;
    private final VehicleRepository vehicles;
    private final AppointmentRepository appointments;
    private final PasswordEncoder passwordEncoder;

    public UserController(
            UserRepository users,
            VehicleRepository vehicles,
            AppointmentRepository appointments,
            PasswordEncoder passwordEncoder) {
        this.users = users;
        this.vehicles = vehicles;
        this.appointments = appointments;
        this.passwordEncoder = passwordEncoder;
    }

    @GetMapping
    public List<UserView> list() {
        return users.findAll().stream().map(UserController::toView).toList();
    }

    @GetMapping("/{id}")
    public UserView get(@PathVariable Long id) {
        return toView(findById(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserView create(@Valid @RequestBody UserPayload payload) {
        if (users.existsByEmailIgnoreCase(payload.email().trim())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already exists");
        }
        User user = new User();
        apply(payload, user);
        return toView(users.save(user));
    }

    @PutMapping("/{id}")
    public UserView update(@PathVariable Long id, @Valid @RequestBody UserPayload payload) {
        User user = findById(id);
        if (users.existsByEmailIgnoreCaseAndIdNot(payload.email().trim(), id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already exists");
        }
        apply(payload, user);
        return toView(users.save(user));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        if (vehicles.existsByOwner_Id(id) || appointments.existsByMechanic_Id(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "User is referenced by service records");
        }
        users.delete(findById(id));
    }

    private User findById(Long id) {
        return users.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }

    private static UserView toView(User user) {
        return new UserView(user.getId(), user.getFullName(), user.getEmail(), user.getPhone(), user.getRole());
    }

    private void apply(UserPayload payload, User user) {
        user.setFullName(payload.fullName().trim());
        user.setEmail(payload.email().trim().toLowerCase(java.util.Locale.ROOT));
        user.setPasswordHash(passwordEncoder.encode(payload.password()));
        user.setPhone(payload.phone());
        user.setRole(payload.role());
    }

    public record UserPayload(
            @NotBlank @Size(max = 150) String fullName,
            @NotBlank @Email String email,
            @NotBlank @Size(min = 10, max = 72) String password,
            @Size(max = 30) String phone,
            @NotNull UserRole role) {
    }

    public record UserView(Long id, String fullName, String email, String phone, UserRole role) {
    }
}
