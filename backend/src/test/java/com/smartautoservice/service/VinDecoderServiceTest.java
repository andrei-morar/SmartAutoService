package com.smartautoservice.service;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.test.web.client.MockRestServiceServer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class VinDecoderServiceTest {

    private static final String BASE_URL = "https://vpic.nhtsa.dot.gov/api/vehicles";
    private static final String VIN = "1HGCM82633A004352";

    @Test
    void decodesAvailableVehicleFieldsAndLeavesEngineCodeAndMileageForManualEntry() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(BASE_URL + "/DecodeVinValuesExtended/" + VIN + "?format=json"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"Results":[{"Make":"HONDA","Model":"Accord","ModelYear":"2003","EngineModel":"K24A4"}]}
                        """, MediaType.APPLICATION_JSON));
        VinDecoderService service = new VinDecoderService(builder.baseUrl(BASE_URL).build());

        VinDecoderService.VinDecodeResult result = service.decode(VIN.toLowerCase());

        assertEquals(VIN, result.vin());
        assertEquals("HONDA", result.make());
        assertEquals("Accord", result.model());
        assertEquals(2003, result.year());
        assertNull(result.engineCode());
        server.verify();
    }

    @Test
    void rejectsMalformedVinBeforeCallingExternalService() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        VinDecoderService service = new VinDecoderService(builder.baseUrl(BASE_URL).build());

        assertThrows(ResponseStatusException.class, () -> service.decode("INVALID"));

        server.verify();
    }

    @Test
    void returnsManualEntryFallbackWhenProviderHasNoVehicleData() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(BASE_URL + "/DecodeVinValuesExtended/" + VIN + "?format=json"))
                .andRespond(withSuccess("""
                        {"Results":[{"Make":"","Model":"","ModelYear":""}]}
                        """, MediaType.APPLICATION_JSON));
        VinDecoderService service = new VinDecoderService(builder.baseUrl(BASE_URL).build());

        VinDecoderService.VinDecodeResult result = service.decode(VIN);

        assertNull(result.make());
        assertNull(result.model());
        assertNull(result.year());
        org.junit.jupiter.api.Assertions.assertTrue(result.note().contains("could not be decoded"));
        server.verify();
    }
}
