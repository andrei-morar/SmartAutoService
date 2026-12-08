package com.smartautoservice.api;

import com.smartautoservice.service.VinDecoderService;
import com.smartautoservice.service.VinDecoderService.VinDecodeResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/vehicles")
public class VinDecoderController {

    private final VinDecoderService vinDecoder;

    public VinDecoderController(VinDecoderService vinDecoder) {
        this.vinDecoder = vinDecoder;
    }

    @PostMapping("/decode-vin")
    @PreAuthorize("hasAnyRole('CLIENT', 'MECHANIC', 'ADMIN')")
    public VinDecodeResult decode(@Valid @RequestBody VinDecodeRequest request) {
        return vinDecoder.decode(request.vin());
    }

    public record VinDecodeRequest(
            @NotBlank @Size(min = 17, max = 17) String vin,
            @AssertTrue(message = "Consent is required before sending a VIN to the external decoder")
            boolean consent) {
    }
}
