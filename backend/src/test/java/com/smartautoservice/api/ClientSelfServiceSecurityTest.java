package com.smartautoservice.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartautoservice.domain.entity.User;
import com.smartautoservice.domain.entity.UserRole;
import com.smartautoservice.domain.repository.UserRepository;
import com.smartautoservice.service.OllamaClient;
import com.smartautoservice.service.OllamaClient.OllamaResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ClientSelfServiceSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private OllamaClient ollama;

    @BeforeEach
    void mockLocalAiResponse() {
        when(ollama.generate(anyString())).thenReturn(new OllamaResult(
                """
                        {"probableCauses":["Exhaust leak"],"recommendedChecks":["Inspect the exhaust system"],"suggestedParts":["Oxygen sensor"]}
                        """,
                40,
                25,
                15));
    }

    @Test
    void clientOwnsVehicleAndAppointmentThroughDiagnosisAndInvoiceFinalization() throws Exception {
        mockMvc.perform(get("/api/vehicles"))
                .andExpect(status().isUnauthorized());

        ClientAccount owner = registerClient();
        ClientAccount otherClient = registerClient();
        String staffToken = createAdminAndLogin();

        mockMvc.perform(get("/api/vehicles/mine")
                        .header("Authorization", bearer(owner.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());

        String vehicleJson = """
                {
                  "vin": "1HGCM82633A%SIX%",
                  "make": "Honda",
                  "model": "Accord",
                  "year": 2020,
                  "engineCode": "K20",
                  "mileage": 45000
                }
                """.replace("%SIX%", UUID.randomUUID().toString().substring(0, 6).toUpperCase());
        MvcResult vehicleResult = mockMvc.perform(post("/api/vehicles/mine")
                        .header("Authorization", bearer(owner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(vehicleJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ownerId").value(owner.id()))
                .andReturn();
        long vehicleId = objectMapper.readTree(vehicleResult.getResponse().getContentAsString())
                .get("id").asLong();

        String appointmentJson = """
                {
                  "vehicleId": %d,
                  "scheduledAt": "2027-01-15T10:00:00",
                  "clientSymptoms": "Engine warning light",
                  "rawObdCodes": "P0420"
                }
                """.formatted(vehicleId);

        mockMvc.perform(post("/api/appointments")
                        .header("Authorization", bearer(otherClient.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(appointmentJson))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/appointments")
                        .header("Authorization", bearer(owner.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(appointmentJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.rawObdCodes").value("P0420"));

        mockMvc.perform(get("/api/appointments/mine")
                        .header("Authorization", bearer(owner.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(get("/api/appointments")
                        .header("Authorization", bearer(owner.token())))
                .andExpect(status().isForbidden());

        JsonNode clientAppointments = objectMapper.readTree(mockMvc.perform(get("/api/appointments/mine")
                        .header("Authorization", bearer(owner.token())))
                .andReturn().getResponse().getContentAsString());
        long appointmentId = clientAppointments.get(0).get("id").asLong();

        String bayJson = """
                {"bayCode":"B-%s","specialization":"General","occupied":true}
                """.formatted(UUID.randomUUID().toString().substring(0, 6).toUpperCase());
        MvcResult bayResult = mockMvc.perform(post("/api/service-bays")
                        .header("Authorization", bearer(staffToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bayJson))
                .andExpect(status().isCreated())
                .andReturn();
        long bayId = objectMapper.readTree(bayResult.getResponse().getContentAsString()).get("id").asLong();

        String assignBayJson = """
                {
                  "vehicleId": %d,
                  "bayId": %d,
                  "scheduledAt": "2027-01-15T10:00:00",
                  "status": "IN_REPAIR",
                  "clientSymptoms": "Engine warning light",
                  "rawObdCodes": "P0420"
                }
                """.formatted(vehicleId, bayId);
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .put("/api/appointments/{id}", appointmentId)
                        .header("Authorization", bearer(staffToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(assignBayJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bayId").value(bayId));

        MvcResult diagnosisResult = mockMvc.perform(post("/api/diagnostics/ai-analyze/{id}", appointmentId)
                        .header("Authorization", bearer(staffToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"rawObdCodes":"P0420","symptoms":"Engine warning light"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.probableCauses[0]").value("Exhaust leak"))
                .andReturn();
        long reportId = objectMapper.readTree(diagnosisResult.getResponse().getContentAsString())
                .get("reportId").asLong();

        String partJson = """
                {
                  "partNumber": "PART-%s",
                  "name": "Oxygen sensor",
                  "brand": "Test Brand",
                  "stockQty": 5,
                  "unitPrice": 12.50
                }
                """.formatted(UUID.randomUUID().toString().substring(0, 6).toUpperCase());
        MvcResult partResult = mockMvc.perform(post("/api/parts-inventory")
                        .header("Authorization", bearer(staffToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(partJson))
                .andExpect(status().isCreated())
                .andReturn();
        long partId = objectMapper.readTree(partResult.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(post("/api/work-orders/{reportId}/assign-part", reportId)
                        .header("Authorization", bearer(staffToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"partId":%d,"quantity":2}
                                """.formatted(partId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.remainingStock").value(3))
                .andExpect(jsonPath("$.partsCost").value(25.0));

        mockMvc.perform(post("/api/appointments/{id}/finalize", appointmentId)
                        .header("Authorization", bearer(staffToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"laborCost":100.00}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAmount").value(125.0))
                .andExpect(jsonPath("$.paymentStatus").value("UNPAID"));

        mockMvc.perform(get("/api/appointments/mine")
                        .header("Authorization", bearer(owner.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("COMPLETED"));
        mockMvc.perform(get("/api/invoices/mine")
                        .header("Authorization", bearer(owner.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].totalAmount").value(125.0));
        mockMvc.perform(get("/api/service-bays/{id}", bayId)
                        .header("Authorization", bearer(staffToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.occupied").value(false));
    }

    private ClientAccount registerClient() throws Exception {
        String email = "client-" + UUID.randomUUID() + "@example.com";
        String request = """
                {
                  "fullName": "Test Client",
                  "email": "%s",
                  "password": "secure-test-password"
                }
                """.formatted(email);
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.role").value("CLIENT"))
                .andReturn();
        JsonNode response = objectMapper.readTree(result.getResponse().getContentAsString());
        return new ClientAccount(response.get("user").get("id").asLong(),
                response.get("accessToken").asText(), email);
    }

    private String createAdminAndLogin() throws Exception {
        String email = "admin-" + UUID.randomUUID() + "@example.com";
        User admin = new User();
        admin.setFullName("Test Administrator");
        admin.setEmail(email);
        admin.setPasswordHash(passwordEncoder.encode("secure-admin-password"));
        admin.setRole(UserRole.ADMIN);
        users.save(admin);

        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"secure-admin-password"}
                                """.formatted(email)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("accessToken").asText();
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    private record ClientAccount(long id, String token, String email) {
    }
}
