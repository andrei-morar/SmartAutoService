package com.smartautoservice.api;

import com.smartautoservice.service.VinDecoderService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class VinDecoderControllerTest {

    private static final String VIN = "1HGCM82633A004352";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private VinDecoderService vinDecoder;

    @Test
    void rejectsLookupWithoutExplicitConsent() throws Exception {
        mockMvc.perform(post("/api/vehicles/decode-vin")
                        .with(user("client").roles("CLIENT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"vin":"%s","consent":false}
                                """.formatted(VIN)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(vinDecoder);
    }

    @Test
    void returnsDecodedFieldsToAuthenticatedClient() throws Exception {
        when(vinDecoder.decode(VIN)).thenReturn(new VinDecoderService.VinDecodeResult(
                VIN, "HONDA", "Accord", 2003, null, "Verify the returned details."));

        mockMvc.perform(post("/api/vehicles/decode-vin")
                        .with(user("client").roles("CLIENT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"vin":"%s","consent":true}
                                """.formatted(VIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.make").value("HONDA"))
                .andExpect(jsonPath("$.model").value("Accord"))
                .andExpect(jsonPath("$.year").value(2003));
    }
}
