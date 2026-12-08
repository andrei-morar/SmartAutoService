package com.smartautoservice.domain.repository;

import com.smartautoservice.domain.entity.Appointment;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppointmentRepository extends JpaRepository<Appointment, Long> {

    boolean existsByVehicle_Id(Long vehicleId);

    boolean existsByMechanic_Id(Long mechanicId);

    boolean existsByBay_Id(Long bayId);
}
