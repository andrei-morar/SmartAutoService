package com.smartautoservice.domain.repository;

import com.smartautoservice.domain.entity.DiagnosticReport;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DiagnosticReportRepository extends JpaRepository<DiagnosticReport, Long> {

    java.util.Optional<DiagnosticReport> findByAppointment_Id(Long appointmentId);

    boolean existsByAppointment_Id(Long appointmentId);
}
