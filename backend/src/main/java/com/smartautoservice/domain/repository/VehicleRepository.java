package com.smartautoservice.domain.repository;

import com.smartautoservice.domain.entity.Vehicle;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VehicleRepository extends JpaRepository<Vehicle, Long> {

    boolean existsByVin(String vin);

    boolean existsByVinAndIdNot(String vin, Long id);

    boolean existsByOwner_Id(Long ownerId);
}
