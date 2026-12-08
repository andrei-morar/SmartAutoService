package com.smartautoservice.domain.repository;

import com.smartautoservice.domain.entity.Invoice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface InvoiceRepository extends JpaRepository<Invoice, Long> {

    Optional<Invoice> findByAppointment_Id(Long appointmentId);

    boolean existsByAppointment_Id(Long appointmentId);

    List<Invoice> findAllByAppointment_Vehicle_Owner_Id(Long ownerId);

    @Query(value = """
            select v.make as make, avg(i.total_amount) as averageRepairCost
            from invoices i
            join appointments a on a.id = i.appointment_id
            join vehicles v on v.id = a.vehicle_id
            group by v.make
            order by averageRepairCost desc
            """, nativeQuery = true)
    List<AverageRepairCostByMake> findAverageRepairCostByMake();

    interface AverageRepairCostByMake {
        String getMake();

        BigDecimal getAverageRepairCost();
    }
}
