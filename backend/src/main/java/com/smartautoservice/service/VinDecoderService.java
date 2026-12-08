package com.smartautoservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.util.regex.Pattern;

@Service
public class VinDecoderService {

    private static final Pattern VIN_PATTERN = Pattern.compile("[A-HJ-NPR-Z0-9]{17}");

    private final RestClient restClient;

    @Autowired
    public VinDecoderService(
            RestClient.Builder builder,
            @Value("${app.vin-decoder.base-url}") String baseUrl) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(3));
        requestFactory.setReadTimeout(Duration.ofSeconds(7));
        this.restClient = builder.clone()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
    }

    VinDecoderService(RestClient restClient) {
        this.restClient = restClient;
    }

    public VinDecodeResult decode(String rawVin) {
        String vin = rawVin.trim().toUpperCase(java.util.Locale.ROOT);
        if (!VIN_PATTERN.matcher(vin).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "VIN must contain 17 letters or digits and cannot contain I, O, or Q");
        }

        JsonNode response;
        try {
            response = restClient.get()
                    .uri("/DecodeVinValuesExtended/{vin}?format=json", vin)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "The external VIN decoder is temporarily unavailable", exception);
        }

        JsonNode result = response == null ? null : response.path("Results").path(0);
        if (result == null || result.isMissingNode() || result.isNull()) {
            return new VinDecodeResult(vin, null, null, null, null,
                    "No vehicle details were returned. Enter the details manually.");
        }

        String make = textOrNull(result, "Make");
        String model = textOrNull(result, "Model");
        Integer year = parseYear(textOrNull(result, "ModelYear"));
        String note = make == null && model == null && year == null
                ? "This VIN could not be decoded. Enter the vehicle details manually."
                : "Verify the returned details; coverage may be incomplete for European or imported vehicles.";
        return new VinDecodeResult(vin, make, model, year, null, note);
    }

    private static String textOrNull(JsonNode source, String field) {
        String value = source.path(field).asText("").trim();
        return value.isEmpty() || "Not Applicable".equalsIgnoreCase(value) ? null : value;
    }

    private static Integer parseYear(String value) {
        if (value == null) {
            return null;
        }
        try {
            int year = Integer.parseInt(value);
            return year >= 1886 ? year : null;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    public record VinDecodeResult(
            String vin,
            String make,
            String model,
            Integer year,
            String engineCode,
            String note) {
    }
}
