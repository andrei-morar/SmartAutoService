package com.smartautoservice.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "diagnostic_reports")
@Getter
@Setter
@NoArgsConstructor
public class DiagnosticReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "appointment_id", nullable = false, unique = true)
    private Appointment appointment;

    @Column(name = "raw_obd_codes", columnDefinition = "TEXT")
    private String rawObdCodes;

    @Column(name = "ai_probable_causes", columnDefinition = "TEXT")
    private String aiProbableCauses;

    @Column(name = "ai_recommended_checks", columnDefinition = "TEXT")
    private String aiRecommendedChecks;

    @Column(name = "ai_suggested_parts", columnDefinition = "TEXT")
    private String aiSuggestedParts;

    @Column(name = "mechanic_verified_notes", columnDefinition = "TEXT")
    private String mechanicVerifiedNotes;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
