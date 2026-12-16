package com.example.estateestimator.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import software.amazon.awssdk.services.s3.S3Client;

/**
 * Проверка единого формата ошибок и Trace ID на реальных HTTP-сценариях:
 * 400/401/403/404/405/409/500, ошибки параметров, multipart и method security.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ErrorHandlingIntegrationTest.BoomController.class)
@Testcontainers(disabledWithoutDocker = true)
class ErrorHandlingIntegrationTest {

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

    @Test
    void badRequestErrorsHaveApiFormatAndTraceId() throws Exception {
        assertTraceId("/api/v1/analytics/rent-estimate?area=75&bedrooms=2",
                get("/api/v1/analytics/rent-estimate").param("area", "75").param("bedrooms", "2"),
                400, "missing_parameter", "zipCode");

        assertTraceId("/api/v1/properties/search?minPrice=abc",
                get("/api/v1/properties/search").param("minPrice", "abc"),
                400, "invalid_parameter", "minPrice");

        assertTraceId("/api/v1/analytics/market-history?from=bad-date",
                get("/api/v1/analytics/market-history")
                        .param("metricName", "ZILLOW_ZHVI").param("from", "bad-date"),
                400, "invalid_parameter", "from");

        assertTraceId("/api/v1/auth/register malformed json",
                post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":"),
                400, "malformed_request", null);

        assertTraceId("/api/v1/auth/register role=admin",
                post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"password123","firstName":"A","lastName":"B","role":"admin"}
                                """.formatted(uniqueEmail())),
                400, "validation_error", "role");
    }

    @Test
    void accessNotFoundMethodAndValidationErrorsAreNotMaskedBySecurity() throws Exception {
        String owner = register("owner");
        String buyer = register("buyer");

        // 403: role check на контроллере объявлений (method security)
        assertTraceId("buyer creates property",
                post("/api/v1/properties")
                        .header("Authorization", "Bearer " + buyer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(propertyBody()),
                403, "forbidden", null);

        // 403: админский эндпоинт для не-админа
        assertTraceId("buyer blocks user",
                post("/api/v1/admin/users/{id}/block", UUID.randomUUID())
                        .header("Authorization", "Bearer " + buyer),
                403, "forbidden", null);

        // 404: доменная ошибка (обработана GlobalExceptionHandler)
        assertTraceId("unknown property",
                get("/api/v1/properties/{id}", UUID.randomUUID())
                        .header("Authorization", "Bearer " + owner),
                404, "property_not_found", null);

        // 404: неизвестный маршрут (NoResourceFoundException)
        assertTraceId("unknown route",
                get("/api/v1/this-route-does-not-exist")
                        .header("Authorization", "Bearer " + owner),
                404, "not_found", null);

        // 400: некорректный UUID в path variable
        assertTraceId("bad uuid path",
                get("/api/v1/properties/not-a-uuid")
                        .header("Authorization", "Bearer " + owner),
                400, "invalid_parameter", "id");

        // 405: неподдерживаемый метод
        assertTraceId("GET logout",
                get("/api/v1/auth/logout")
                        .header("Authorization", "Bearer " + owner),
                405, "method_not_allowed", null);

        // 409: дубликат email
        String email = uniqueEmail();
        register("buyer", email);
        assertTraceId("duplicate email",
                post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"password123","firstName":"A","lastName":"B","role":"buyer"}
                                """.formatted(email)),
                409, "email_already_used", null);
    }

    @Test
    void unexpectedErrorReturnsInternalErrorWithTraceId() throws Exception {
        String token = register("owner");
        MvcResult result = mockMvc.perform(get("/api/v1/test/boom")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error").value("internal_error"))
                .andExpect(jsonPath("$.traceId").isString())
                .andReturn();
        assertTraceMatchesHeader(result);
    }

    @Test
    void traceIdIsUniqueForEachRequest() throws Exception {
        MvcResult first = mockMvc.perform(get("/api/v1/analytics/rent-estimate")
                        .param("area", "75").param("bedrooms", "2"))
                .andExpect(status().isBadRequest())
                .andReturn();
        MvcResult second = mockMvc.perform(get("/api/v1/analytics/rent-estimate")
                        .param("area", "75").param("bedrooms", "2"))
                .andExpect(status().isBadRequest())
                .andReturn();
        String firstTrace = first.getResponse().getHeader("X-Trace-Id");
        String secondTrace = second.getResponse().getHeader("X-Trace-Id");
        assertThat(firstTrace).isNotBlank();
        assertThat(secondTrace).isNotBlank().isNotEqualTo(firstTrace);
        assertTraceMatchesHeader(first);
        assertTraceMatchesHeader(second);
    }

    private void assertTraceId(String label,
                               org.springframework.test.web.servlet.RequestBuilder request,
                               int expectedStatus,
                               String expectedError,
                               String expectedField) throws Exception {
        MvcResult result = mockMvc.perform(request)
                .andExpect(status().is(expectedStatus))
                .andExpect(header().exists("X-Trace-Id"))
                .andExpect(jsonPath("$.status").value(expectedStatus))
                .andExpect(jsonPath("$.error").value(expectedError))
                .andExpect(jsonPath("$.message").isString())
                .andExpect(jsonPath("$.path").isString())
                .andExpect(jsonPath("$.traceId").isString())
                .andReturn();
        if (expectedField != null) {
            JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
            assertThat(body.get("fieldErrors")).as(label).isNotNull();
            assertThat(body.get("fieldErrors").has(expectedField)).as(label).isTrue();
        }
        assertTraceMatchesHeader(result);
    }

    private void assertTraceMatchesHeader(MvcResult result) throws Exception {
        String headerTrace = result.getResponse().getHeader("X-Trace-Id");
        assertThat(headerTrace).isNotBlank();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(body.get("traceId").asText()).isEqualTo(headerTrace);
    }

    private String uniqueEmail() {
        return "error-test-" + UUID.randomUUID() + "@example.com";
    }

    private String register(String role) throws Exception {
        return register(role, uniqueEmail());
    }

    private String register(String role, String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"password123","firstName":"Error","lastName":"Test","role":"%s"}
                                """.formatted(email, role)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("accessToken").asText();
    }

    private String propertyBody() {
        return """
                {
                  "title": "Error handling test",
                  "description": "Test",
                  "price": 250000.00,
                  "currency": "USD",
                  "propertyType": "apartment",
                  "area": 75.00,
                  "rooms": 4,
                  "bedrooms": 2,
                  "location": {
                    "zipCode": "23220",
                    "country": "US",
                    "region": "VA",
                    "city": "Richmond",
                    "latitude": 37.54810000,
                    "longitude": -77.45380000
                  }
                }
                """;
    }

    @TestConfiguration
    @RestController
    static class BoomController {
        @GetMapping("/api/v1/test/boom")
        String boom() {
            throw new IllegalStateException("Synthetic failure for 500 handler test");
        }
    }
}
