package com.smartautoservice.domain.repository;

import com.smartautoservice.domain.entity.Appointment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface AppointmentRepository extends JpaRepository<Appointment, Long> {

    java.util.List<Appointment> findAllByVehicle_Owner_Id(Long ownerId);

    @Query("select a.vehicle.owner.email from Appointment a where a.id = :appointmentId")
    Optional<String> findOwnerEmailById(@Param("appointmentId") Long appointmentId);

    boolean existsByVehicle_Id(Long vehicleId);

    boolean existsByMechanic_Id(Long mechanicId);

    boolean existsByBay_Id(Long bayId);
}
