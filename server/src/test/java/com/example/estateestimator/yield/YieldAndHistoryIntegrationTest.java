package com.example.estateestimator.yield;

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
class YieldAndHistoryIntegrationTest {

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
    void seed() {
        jdbc.update("delete from hud_market_data where zip_code = '24000'");
        jdbc.update("""
                insert into hud_market_data (zip_code, bedrooms, median_rent, fiscal_year, source_id)
                values ('24000', 1, 1000.00, 2025, 1),
                       ('24000', 2, 1200.00, 2025, 1),
                       ('24000', 3, 1520.00, 2025, 1),
                       ('24000', 4, 1800.00, 2025, 1),
                       ('24000', 1, 1050.00, 2026, 1),
                       ('24000', 2, 1250.00, 2026, 1),
                       ('24000', 3, 1600.00, 2026, 1),
                       ('24000', 4, 1900.00, 2026, 1)
                """);
        jdbc.update("delete from market_history where zip_code = '24000' and metric_name = 'ZILLOW_ZHVI'");
        jdbc.update("""
                insert into market_history (territory_level, zip_code, region_code, metric_name,
                                             period_date, value, source_id)
                values ('zip', '24000', '', 'ZILLOW_ZHVI', '2024-01-01', 245000.00, 3),
                       ('zip', '24000', '', 'ZILLOW_ZHVI', '2025-01-01', 252000.00, 3)
                """);
    }

    @Test
    void publicGrossYieldReturnsAvailableAndHandlesBoundaryCases() throws Exception {
        mockMvc.perform(get("/api/v1/analytics/gross-yield")
                        .param("price", "250000.00")
                        .param("priceCurrency", "USD")
                        .param("zipCode", "24000")
                        .param("area", "75")
                        .param("bedrooms", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("available"))
                .andExpect(jsonPath("$.grossAnnualYieldPercent").value(6.0))
                .andExpect(jsonPath("$.grossAnnualRent").value(15000.0))
                .andExpect(jsonPath("$.estimatedMonthlyRent").value(1250.0))
                .andExpect(jsonPath("$.rentalSource.code").value("HUD_FMR"))
                .andExpect(jsonPath("$.priceSource").value("request_input"))
                .andExpect(jsonPath("$.methodology").isString());

        mockMvc.perform(get("/api/v1/analytics/gross-yield")
                        .param("zipCode", "24000").param("area", "75").param("bedrooms", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("no_data"))
                .andExpect(jsonPath("$.reason").value("price_missing"))
                .andExpect(jsonPath("$.grossAnnualYieldPercent").value(org.hamcrest.Matchers.nullValue()));

        mockMvc.perform(get("/api/v1/analytics/gross-yield")
                        .param("price", "0").param("zipCode", "24000")
                        .param("area", "75").param("bedrooms", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("no_data"))
                .andExpect(jsonPath("$.reason").value("price_not_positive"));

        mockMvc.perform(get("/api/v1/analytics/gross-yield")
                        .param("price", "250000").param("priceCurrency", "EUR")
                        .param("zipCode", "24000").param("area", "75").param("bedrooms", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("no_data"))
                .andExpect(jsonPath("$.reason").value("currency_mismatch"));
    }

    @Test
    void propertyEndpointsReturnYieldAndRentHistory() throws Exception {
        String token = registerOwner();
        String propertyId = createProperty(token, "USD");

        mockMvc.perform(get("/api/v1/properties/{id}/gross-yield", propertyId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.propertyId").value(propertyId))
                .andExpect(jsonPath("$.status").value("available"))
                .andExpect(jsonPath("$.grossAnnualYieldPercent").value(6.0))
                .andExpect(jsonPath("$.priceSource").value("property_listing"));

        mockMvc.perform(get("/api/v1/analytics/rent-history")
                        .param("zipCode", "24000").param("area", "75").param("bedrooms", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.points.length()").value(2))
                .andExpect(jsonPath("$.points[0].fiscalYear").value(2025))
                .andExpect(jsonPath("$.points[0].estimatedMonthlyRent").value(1200.0))
                .andExpect(jsonPath("$.points[0].source.code").value("HUD_FMR"))
                .andExpect(jsonPath("$.points[0].dataLoadedAt").isString())
                .andExpect(jsonPath("$.points[1].fiscalYear").value(2026))
                .andExpect(jsonPath("$.points[1].estimatedMonthlyRent").value(1250.0));

        mockMvc.perform(get("/api/v1/analytics/rent-history")
                        .param("zipCode", "24000").param("area", "75").param("bedrooms", "2")
                        .param("fromYear", "2025").param("toYear", "2025"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.points.length()").value(1))
                .andExpect(jsonPath("$.fromYear").value(2025))
                .andExpect(jsonPath("$.toYear").value(2025));
    }

    @Test
    void propertyWithNonUsdPriceReturnsCurrencyMismatch() throws Exception {
        String token = registerOwner();
        String propertyId = createProperty(token, "EUR");

        mockMvc.perform(get("/api/v1/properties/{id}/gross-yield", propertyId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("no_data"))
                .andExpect(jsonPath("$.reason").value("currency_mismatch"));
    }

    @Test
    void marketHistoryReturnsPeriodSourceAndDates() throws Exception {
        mockMvc.perform(get("/api/v1/analytics/market-history")
                        .param("territoryLevel", "zip")
                        .param("zipCode", "24000")
                        .param("metricName", "ZILLOW_ZHVI")
                        .param("from", "2024-01-01")
                        .param("to", "2025-12-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.points.length()").value(2))
                .andExpect(jsonPath("$.points[0].periodDate").value("2024-01-01"))
                .andExpect(jsonPath("$.points[0].value").value(245000.0))
                .andExpect(jsonPath("$.points[0].source.code").value("ZILLOW_ZHVI"))
                .andExpect(jsonPath("$.points[0].dataLoadedAt").isString())
                .andExpect(jsonPath("$.points[1].periodDate").value("2025-01-01"))
                .andExpect(jsonPath("$.from").value("2024-01-01"))
                .andExpect(jsonPath("$.to").value("2025-12-31"));

        mockMvc.perform(get("/api/v1/analytics/market-history"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_analytics_query"));
    }

    private String registerOwner() throws Exception {
        String email = "yield-" + UUID.randomUUID() + "@example.com";
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"password123","firstName":"Yield","lastName":"Owner","role":"owner"}
                                """.formatted(email)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private String createProperty(String token, String currency) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/properties")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Yield test property",
                                  "description": "Yield and history",
                                  "price": 250000.00,
                                  "currency": "%s",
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
                                """.formatted(currency)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return body.get("id").asText();
    }
}
