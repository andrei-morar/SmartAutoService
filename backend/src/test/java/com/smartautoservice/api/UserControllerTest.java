package com.smartautoservice.api;

import com.smartautoservice.domain.entity.User;
import com.smartautoservice.domain.repository.AppointmentRepository;
import com.smartautoservice.domain.repository.UserRepository;
import com.smartautoservice.domain.repository.VehicleRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UserControllerTest {

    @Test
    void createStoresBcryptEncodedPassword() {
        UserRepository users = mock(UserRepository.class);
        when(users.existsByEmail("client@example.com")).thenReturn(false);
        when(users.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        UserController controller = new UserController(
                users,
                mock(VehicleRepository.class),
                mock(AppointmentRepository.class),
                encoder);

        controller.create(new UserController.UserPayload(
                "Test Client", "client@example.com", "local-test-password", "0712345678",
                com.smartautoservice.domain.entity.UserRole.CLIENT));

        org.mockito.ArgumentCaptor<User> userCaptor = org.mockito.ArgumentCaptor.forClass(User.class);
        org.mockito.Mockito.verify(users).save(userCaptor.capture());
        String storedPassword = userCaptor.getValue().getPasswordHash();
        assertNotEquals("local-test-password", storedPassword);
        assertTrue(encoder.matches("local-test-password", storedPassword));
    }
}
