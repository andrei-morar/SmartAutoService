package com.smartautoservice.service;

import com.smartautoservice.api.AppointmentController.AppointmentChanged;
import com.smartautoservice.domain.entity.AppointmentStatus;
import com.smartautoservice.domain.repository.AppointmentRepository;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Instant;

@Component
public class ServiceNotificationListener {

    private final SimpMessagingTemplate messagingTemplate;
    private final AppointmentRepository appointments;

    public ServiceNotificationListener(
            SimpMessagingTemplate messagingTemplate,
            AppointmentRepository appointments) {
        this.messagingTemplate = messagingTemplate;
        this.appointments = appointments;
    }

    @TransactionalEventListener
    public void onAppointmentChanged(AppointmentChanged event) {
        sendNotification(new ServiceNotification(
                "STATUS_CHANGED", event.appointmentId(), null, event.status(),
                "Appointment status updated", Instant.now()));
    }

    @TransactionalEventListener
    public void onDiagnosisReady(DiagnosisReady event) {
        sendNotification(new ServiceNotification(
                "DIAGNOSIS_READY", event.appointmentId(), event.reportId(), null,
                "AI diagnosis is ready", Instant.now()));
    }

    private void sendNotification(ServiceNotification notification) {
        messagingTemplate.convertAndSend("/topic/appointments", notification);
        appointments.findOwnerEmailById(notification.appointmentId()).ifPresent(email ->
                messagingTemplate.convertAndSendToUser(email, "/queue/notifications", notification));
    }

    public record DiagnosisReady(Long appointmentId, Long reportId) {
    }

    public record ServiceNotification(
            String type,
            Long appointmentId,
            Long reportId,
            AppointmentStatus status,
            String message,
            Instant occurredAt) {
    }
}
