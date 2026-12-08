package com.smartautoservice.domain.repository;

import com.smartautoservice.domain.entity.Vehicle;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface VehicleRepository extends JpaRepository<Vehicle, Long> {

    List<Vehicle> findAllByOwner_Id(Long ownerId);

    Optional<Vehicle> findByIdAndOwner_Id(Long id, Long ownerId);

    boolean existsByVin(String vin);

    boolean existsByVinAndIdNot(String vin, Long id);

    boolean existsByOwner_Id(Long ownerId);
}
