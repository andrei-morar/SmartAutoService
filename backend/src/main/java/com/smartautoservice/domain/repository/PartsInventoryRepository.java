package com.smartautoservice.domain.repository;

import com.smartautoservice.domain.entity.PartsInventory;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface PartsInventoryRepository extends JpaRepository<PartsInventory, Long> {

    boolean existsByPartNumber(String partNumber);

    boolean existsByPartNumberAndIdNot(String partNumber, Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select part from PartsInventory part where part.id = :id")
    Optional<PartsInventory> findByIdForUpdate(@Param("id") Long id);
}
