package com.smartautoservice.api;

import com.smartautoservice.service.WorkOrderService;
import com.smartautoservice.service.WorkOrderService.AssignedPart;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/work-orders")
@PreAuthorize("hasAnyRole('ADMIN', 'MECHANIC')")
public class WorkOrderController {

    private final WorkOrderService workOrders;

    public WorkOrderController(WorkOrderService workOrders) {
        this.workOrders = workOrders;
    }

    @PostMapping("/{reportId}/assign-part")
    public AssignedPart assignPart(
            @PathVariable Long reportId,
            @Valid @RequestBody AssignPartRequest request) {
        return workOrders.assignPart(reportId, request.partId(), request.quantity());
    }

    public record AssignPartRequest(@NotNull Long partId, @NotNull @Positive Integer quantity) {
    }
}
