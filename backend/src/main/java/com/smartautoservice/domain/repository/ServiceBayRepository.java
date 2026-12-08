package com.smartautoservice.domain.repository;

import com.smartautoservice.domain.entity.ServiceBay;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface ServiceBayRepository extends JpaRepository<ServiceBay, Long> {

    boolean existsByBayCode(String bayCode);

    boolean existsByBayCodeAndIdNot(String bayCode, Long id);

    @Query("""
            select b from ServiceBay b
            where b.occupied = false
              and (:specialization is null or b.specialization = :specialization)
              and not exists (
                  select a.id from Appointment a
                  where a.bay = b
                    and a.scheduledAt >= :dayStart
                    and a.scheduledAt < :dayEnd
                    and a.status <> com.smartautoservice.domain.entity.AppointmentStatus.COMPLETED
              )
            order by b.bayCode
            """)
    List<ServiceBay> findAvailableBays(
            @Param("specialization") String specialization,
            @Param("dayStart") LocalDateTime dayStart,
            @Param("dayEnd") LocalDateTime dayEnd);
}
