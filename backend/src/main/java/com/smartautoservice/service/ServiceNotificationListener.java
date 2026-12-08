package com.smartautoservice.service;

import com.smartautoservice.api.AppointmentController.AppointmentChanged;
import com.smartautoservice.domain.entity.AppointmentStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Instant;

@Component
public class ServiceNotificationListener {

    private final SimpMessagingTemplate messagingTemplate;

    public ServiceNotificationListener(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    @TransactionalEventListener
    public void onAppointmentChanged(AppointmentChanged event) {
        messagingTemplate.convertAndSend(
                "/topic/appointments",
                new ServiceNotification("STATUS_CHANGED", event.appointmentId(), null, event.status(),
                        "Appointment status updated", Instant.now()));
    }

    @TransactionalEventListener
    public void onDiagnosisReady(DiagnosisReady event) {
        messagingTemplate.convertAndSend(
                "/topic/appointments",
                new ServiceNotification("DIAGNOSIS_READY", event.appointmentId(), event.reportId(), null,
                        "AI diagnosis is ready", Instant.now()));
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
