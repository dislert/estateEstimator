package com.example.estateestimator.rental;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import software.amazon.awssdk.services.s3.S3Client;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class RentalEstimateIntegrationTest {

    @Container
    static final PostgreSQLContainer PG = new PostgreSQLContainer(
            DockerImageName.parse("postgis/postgis:16-3.4").asCompatibleSubstituteFor("postgres"))
            .withDatabaseName("app")
            .withUsername("app")
            .withPassword("app");

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", PG::getJdbcUrl);
        registry.add("spring.datasource.username", PG::getUsername);
        registry.add("spring.datasource.password", PG::getPassword);
        registry.add("app.jwt.secret", () -> "test-secret-key-test-secret-key-0123456789");
        registry.add("app.rate-limit.login-per-minute", () -> "1000");
        registry.add("app.rate-limit.register-per-minute", () -> "1000");
    }

    @MockitoBean
    S3Client s3Client;

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void seedHudRates() {
        jdbc.update("delete from hud_market_data where zip_code in ('24000', '24500')");
        jdbc.update("""
                insert into hud_market_data (zip_code, bedrooms, median_rent, fiscal_year, source_id)
                values ('24000', 1, 1050.00, 2026, 1),
                       ('24000', 2, 1250.00, 2026, 1),
                       ('24000', 3, 1600.00, 2026, 1),
                       ('24000', 4, 1900.00, 2026, 1)
                """);
        jdbc.update("""
                insert into hud_market_data (zip_code, bedrooms, median_rent, fiscal_year, source_id)
                values ('24500', 1, 1100.00, 2026, 1)
                """);
    }

    @Test
    void publicEndpointReturnsEstimate() throws Exception {
        mockMvc.perform(get("/api/v1/analytics/rent-estimate")
                        .param("zipCode", "24000")
                        .param("area", "75")
                        .param("bedrooms", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("available"))
                .andExpect(jsonPath("$.estimatedMonthlyRent").value(1250.00))
                .andExpect(jsonPath("$.hudBaseRate").value(1250.00))
                .andExpect(jsonPath("$.fiscalYear").value(2026))
                .andExpect(jsonPath("$.source.code").value("HUD_FMR"))
                .andExpect(jsonPath("$.methodology").isString());
    }

    @Test
    void publicEndpointReturnsNoDataForUnknownZip() throws Exception {
        mockMvc.perform(get("/api/v1/analytics/rent-estimate")
                        .param("zipCode", "99999")
                        .param("area", "75")
                        .param("bedrooms", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("no_data"))
                .andExpect(jsonPath("$.reason").value("hud_data_missing"))
                .andExpect(jsonPath("$.estimatedMonthlyRent").value(nullValue()));
    }

    @Test
    void publicEndpointReturnsNoDataWhenBaseRateMissing() throws Exception {
        mockMvc.perform(get("/api/v1/analytics/rent-estimate")
                        .param("zipCode", "24500")
                        .param("area", "75")
                        .param("bedrooms", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("no_data"))
                .andExpect(jsonPath("$.reason").value("hud_base_rate_missing"));
    }

    @Test
    void publicEndpointRejectsInvalidInput() throws Exception {
        mockMvc.perform(get("/api/v1/analytics/rent-estimate")
                        .param("zipCode", "24000")
                        .param("area", "0")
                        .param("bedrooms", "2"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_rental_input"));
    }

    @Test
    void propertyEndpointUsesPropertyCharacteristics() throws Exception {
        String token = registerOwner();
        String propertyId = createProperty(token);

        mockMvc.perform(get("/api/v1/properties/{id}/rent-estimate", propertyId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.propertyId").value(propertyId))
                .andExpect(jsonPath("$.zipCode").value("24000"))
                .andExpect(jsonPath("$.bedrooms").value(2))
                .andExpect(jsonPath("$.status").value("available"))
                .andExpect(jsonPath("$.estimatedMonthlyRent").value(1250.00));
    }

    private String registerOwner() throws Exception {
        String email = "rental-" + UUID.randomUUID() + "@example.com";
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"password123","firstName":"Rental","lastName":"Owner","role":"owner"}
                                """.formatted(email)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return body.get("accessToken").asText();
    }

    private String createProperty(String token) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/properties")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Rental test property",
                                  "description": "HUD estimate",
                                  "price": 250000.00,
                                  "currency": "USD",
                                  "propertyType": "apartment",
                                  "area": 75.00,
                                  "rooms": 4,
                                  "bedrooms": 2,
                                  "location": {
                                    "zipCode": "24000",
                                    "country": "US",
                                    "region": "VA",
                                    "city": "Richmond",
                                    "latitude": 37.54810000,
                                    "longitude": -77.45380000
                                  }
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }
}
