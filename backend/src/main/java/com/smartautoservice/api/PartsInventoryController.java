package com.smartautoservice.api;

import com.smartautoservice.domain.entity.PartsInventory;
import com.smartautoservice.domain.repository.PartsInventoryRepository;
import com.smartautoservice.domain.repository.WorkOrderPartRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/parts-inventory")
@PreAuthorize("hasAnyRole('ADMIN', 'MECHANIC')")
public class PartsInventoryController {

    private final PartsInventoryRepository partsRepository;
    private final WorkOrderPartRepository workOrderParts;

    public PartsInventoryController(
            PartsInventoryRepository partsRepository,
            WorkOrderPartRepository workOrderParts) {
        this.partsRepository = partsRepository;
        this.workOrderParts = workOrderParts;
    }

    @GetMapping
    public List<PartsInventory> list() {
        return partsRepository.findAll();
    }

    @GetMapping("/{id}")
    public PartsInventory get(@PathVariable Long id) {
        return findById(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PartsInventory create(@Valid @RequestBody PartPayload payload) {
        if (partsRepository.existsByPartNumber(payload.partNumber())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Part number already exists");
        }
        PartsInventory part = new PartsInventory();
        apply(payload, part);
        return partsRepository.save(part);
    }

    @PutMapping("/{id}")
    public PartsInventory update(@PathVariable Long id, @Valid @RequestBody PartPayload payload) {
        PartsInventory part = findById(id);
        if (partsRepository.existsByPartNumberAndIdNot(payload.partNumber(), id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Part number already exists");
        }
        apply(payload, part);
        return partsRepository.save(part);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        if (workOrderParts.existsByPart_Id(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Part is used by a work order");
        }
        partsRepository.delete(findById(id));
    }

    private PartsInventory findById(Long id) {
        return partsRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Part not found"));
    }

    private void apply(PartPayload payload, PartsInventory part) {
        part.setPartNumber(payload.partNumber());
        part.setName(payload.name());
        part.setBrand(payload.brand());
        part.setStockQty(payload.stockQty());
        part.setUnitPrice(payload.unitPrice());
    }

    public record PartPayload(
            @NotBlank String partNumber,
            @NotBlank String name,
            String brand,
            @NotNull @PositiveOrZero Integer stockQty,
            @NotNull @DecimalMin("0.00") BigDecimal unitPrice) {
    }
}
