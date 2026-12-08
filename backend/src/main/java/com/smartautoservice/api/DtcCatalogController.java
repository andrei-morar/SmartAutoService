package com.smartautoservice.api;

import com.smartautoservice.domain.entity.DtcCatalog;
import com.smartautoservice.domain.repository.DtcCatalogRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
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

import java.util.List;

@RestController
@RequestMapping("/api/dtc-catalog")
@PreAuthorize("hasAnyRole('ADMIN', 'MECHANIC')")
public class DtcCatalogController {

    private final DtcCatalogRepository catalogRepository;

    public DtcCatalogController(DtcCatalogRepository catalogRepository) {
        this.catalogRepository = catalogRepository;
    }

    @GetMapping
    public List<DtcCatalog> list() {
        return catalogRepository.findAll();
    }

    @GetMapping("/{id}")
    public DtcCatalog get(@PathVariable Long id) {
        return findById(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DtcCatalog create(@Valid @RequestBody DtcPayload payload) {
        DtcCatalog item = new DtcCatalog();
        apply(payload, item);
        return catalogRepository.save(item);
    }

    @PutMapping("/{id}")
    public DtcCatalog update(@PathVariable Long id, @Valid @RequestBody DtcPayload payload) {
        DtcCatalog item = findById(id);
        apply(payload, item);
        return catalogRepository.save(item);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        catalogRepository.delete(findById(id));
    }

    private DtcCatalog findById(Long id) {
        return catalogRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "DTC code not found"));
    }

    private void apply(DtcPayload payload, DtcCatalog item) {
        item.setCode(payload.code().toUpperCase());
        item.setSystemType(payload.systemType());
        item.setStandardDescription(payload.standardDescription());
        item.setSeverity(payload.severity());
    }

    public record DtcPayload(
            @NotBlank String code,
            String systemType,
            @NotBlank String standardDescription,
            String severity) {
    }
}
