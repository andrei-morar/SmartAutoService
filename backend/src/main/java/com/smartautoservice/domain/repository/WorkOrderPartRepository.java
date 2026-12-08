package com.smartautoservice.domain.repository;

import com.smartautoservice.domain.entity.WorkOrderPart;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface WorkOrderPartRepository extends JpaRepository<WorkOrderPart, Long> {

    List<WorkOrderPart> findAllByReport_Id(Long reportId);

    boolean existsByPart_Id(Long partId);

    boolean existsByReport_Id(Long reportId);
}
