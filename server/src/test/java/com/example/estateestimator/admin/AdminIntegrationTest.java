package com.example.estateestimator.admin;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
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
class AdminIntegrationTest {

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

    @Test
    void adminBlocksAndUnblocksUserAndBlockedTokensAreRejected() throws Exception {
        Session admin = createAdmin();
        Session victim = register("buyer");

        mockMvc.perform(post("/api/v1/admin/users/{id}/block", victim.id())
                        .header("Authorization", "Bearer " + admin.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.blocked").value(true));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(victim.email())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("account_blocked"));

        mockMvc.perform(get("/api/v1/users/me")
                        .header("Authorization", "Bearer " + victim.token()))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/admin/users/{id}/block", victim.id())
                        .header("Authorization", "Bearer " + victim.token()))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/admin/users/{id}/unblock", victim.id())
                        .header("Authorization", "Bearer " + admin.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.blocked").value(false));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(victim.email())))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/admin/users/{id}/block", victim.id())
                        .header("Authorization", "Bearer " + admin.token()))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/admin/users/{id}/block", admin.id())
                        .header("Authorization", "Bearer " + admin.token()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_admin_operation"));

        mockMvc.perform(post("/api/v1/admin/users/{id}/unblock", UUID.randomUUID())
                        .header("Authorization", "Bearer " + admin.token()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("user_not_found"));
    }

    @Test
    void nonAdminCannotUseAdminEndpoints() throws Exception {
        Session user = register("buyer");
        Session other = register("buyer");

        mockMvc.perform(post("/api/v1/admin/users/{id}/block", other.id())
                        .header("Authorization", "Bearer " + user.token()))
                .andExpect(status().isForbidden());

        mockMvc.perform(multipart("/api/v1/admin/hud/import")
                        .file(csvFile("zip_code,bedrooms,median_rent,fiscal_year\n24999,2,1250,2026\n"))
                        .header("Authorization", "Bearer " + user.token()))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminUnpublishesPropertyAndItDisappearsFromSearch() throws Exception {
        Session admin = createAdmin();
        Session owner = register("owner");
        String propertyId = createPublishedProperty(owner.token(), "Adminville", "24998");

        mockMvc.perform(get("/api/v1/properties/search").param("city", "Adminville"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(post("/api/v1/admin/properties/{id}/unpublish", propertyId)
                        .header("Authorization", "Bearer " + admin.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("archived"));

        mockMvc.perform(get("/api/v1/properties/search").param("city", "Adminville"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void adminListsUsersAndPropertiesWithFilters() throws Exception {
        Session admin = createAdmin();
        Session owner = register("owner");
        Session buyer = register("buyer");
        String city = "AdminListCity-" + UUID.randomUUID();
        String publishedId = createPublishedProperty(owner.token(), city, "24997");
        String draftId = createDraftProperty(owner.token(), city, "24997");

        MvcResult usersResult = mockMvc.perform(get("/api/v1/admin/users")
                        .header("Authorization", "Bearer " + admin.token()))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode users = objectMapper.readTree(usersResult.getResponse().getContentAsString());
        org.assertj.core.api.Assertions.assertThat(users.isArray()).isTrue();
        java.util.List<String> emails = new java.util.ArrayList<>();
        users.forEach(node -> emails.add(node.get("email").asText()));
        org.assertj.core.api.Assertions.assertThat(emails)
                .contains(admin.email(), owner.email(), buyer.email());

        mockMvc.perform(get("/api/v1/admin/users")
                        .param("q", buyer.email().toUpperCase())
                        .header("Authorization", "Bearer " + admin.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].email").value(buyer.email()))
                .andExpect(jsonPath("$[0].roles[0]").value("buyer"))
                .andExpect(jsonPath("$[0].blocked").value(false));

        MvcResult propsResult = mockMvc.perform(get("/api/v1/admin/properties")
                        .param("q", city)
                        .header("Authorization", "Bearer " + admin.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andReturn();
        JsonNode props = objectMapper.readTree(propsResult.getResponse().getContentAsString());
        org.assertj.core.api.Assertions.assertThat(props.isArray()).isTrue();

        mockMvc.perform(get("/api/v1/admin/properties")
                        .param("q", city)
                        .param("status", "published")
                        .header("Authorization", "Bearer " + admin.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(publishedId))
                .andExpect(jsonPath("$[0].status").value("published"))
                .andExpect(jsonPath("$[0].ownerEmail").value(owner.email()))
                .andExpect(jsonPath("$[0].city").value(city))
                .andExpect(jsonPath("$[0].zipCode").value("24997"));

        mockMvc.perform(get("/api/v1/admin/properties")
                        .param("q", city)
                        .param("status", "draft")
                        .header("Authorization", "Bearer " + admin.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(draftId))
                .andExpect(jsonPath("$[0].status").value("draft"));

        mockMvc.perform(get("/api/v1/admin/properties")
                        .param("status", "sold")
                        .header("Authorization", "Bearer " + admin.token()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_admin_operation"))
                .andExpect(jsonPath("$.traceId").isString());

        mockMvc.perform(get("/api/v1/admin/users")
                        .header("Authorization", "Bearer " + buyer.token()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("forbidden"));
        mockMvc.perform(get("/api/v1/admin/properties")
                        .header("Authorization", "Bearer " + buyer.token()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("forbidden"));
        mockMvc.perform(get("/api/v1/admin/properties"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("unauthorized"));
    }

    @Test
    void adminErrorsHaveTraceIdAndMissingFileIsRejected() throws Exception {
        Session admin = createAdmin();

        MvcResult missingFile = mockMvc.perform(multipart("/api/v1/admin/hud/import")
                        .header("Authorization", "Bearer " + admin.token()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("missing_parameter"))
                .andExpect(jsonPath("$.fieldErrors.file").isString())
                .andExpect(jsonPath("$.traceId").isString())
                .andReturn();
        String fileTraceId = missingFile.getResponse().getHeader("X-Trace-Id");
        org.assertj.core.api.Assertions.assertThat(fileTraceId).isNotBlank();
        org.assertj.core.api.Assertions.assertThat(
                        objectMapper.readTree(missingFile.getResponse().getContentAsString())
                                .get("traceId").asText())
                .isEqualTo(fileTraceId);

        MvcResult missingProperty = mockMvc.perform(post(
                                "/api/v1/admin/properties/{id}/unpublish", UUID.randomUUID())
                        .header("Authorization", "Bearer " + admin.token()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("property_not_found"))
                .andExpect(jsonPath("$.traceId").isString())
                .andReturn();
        org.assertj.core.api.Assertions.assertThat(
                        objectMapper.readTree(missingProperty.getResponse().getContentAsString())
                                .get("traceId").asText())
                .isEqualTo(missingProperty.getResponse().getHeader("X-Trace-Id"));

        MvcResult missingUser = mockMvc.perform(post(
                                "/api/v1/admin/users/{id}/block", UUID.randomUUID())
                        .header("Authorization", "Bearer " + admin.token()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("user_not_found"))
                .andExpect(jsonPath("$.traceId").isString())
                .andReturn();
        org.assertj.core.api.Assertions.assertThat(
                        objectMapper.readTree(missingUser.getResponse().getContentAsString())
                                .get("traceId").asText())
                .isEqualTo(missingUser.getResponse().getHeader("X-Trace-Id"));
    }

    @Test
    void adminImportsHudCsvUpsertsAndValidatesErrors() throws Exception {
        Session admin = createAdmin();
        String csv = """
                zip_code,bedrooms,median_rent,fiscal_year
                24999,1,"$1,050.00",2026
                24999,2,"$1,250.00",2026
                """;

        mockMvc.perform(multipart("/api/v1/admin/hud/import")
                        .file(csvFile(csv))
                        .header("Authorization", "Bearer " + admin.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.processed").value(2))
                .andExpect(jsonPath("$.inserted").value(2))
                .andExpect(jsonPath("$.updated").value(0))
                .andExpect(jsonPath("$.sourceCode").value("HUD_FMR"))
                .andExpect(jsonPath("$.fiscalYears[0]").value(2026));

        String updatedCsv = """
                zip_code,bedrooms,median_rent,fiscal_year
                24999,1,"$1,100.00",2026
                24999,2,"$1,300.00",2026
                """;
        mockMvc.perform(multipart("/api/v1/admin/hud/import")
                        .file(csvFile(updatedCsv))
                        .header("Authorization", "Bearer " + admin.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.inserted").value(0))
                .andExpect(jsonPath("$.updated").value(2));

        Integer rows = jdbc.queryForObject(
                "select count(*) from hud_market_data where zip_code = '24999'", Integer.class);
        org.assertj.core.api.Assertions.assertThat(rows).isEqualTo(2);

        mockMvc.perform(get("/api/v1/analytics/rent-estimate")
                        .param("zipCode", "24999").param("area", "75").param("bedrooms", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estimatedMonthlyRent").value(1300.0));

        Integer before = jdbc.queryForObject(
                "select count(*) from hud_market_data where zip_code = '24999'", Integer.class);
        String invalidCsv = """
                zip_code,bedrooms,median_rent,fiscal_year
                24999,3,1600,2026
                24999,4,-1,2026
                """;
        mockMvc.perform(multipart("/api/v1/admin/hud/import")
                        .file(csvFile(invalidCsv))
                        .header("Authorization", "Bearer " + admin.token()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_hud_csv"))
                .andExpect(jsonPath("$.fieldErrors['row 3']").isString())
                .andExpect(jsonPath("$.traceId").isString());

        Integer after = jdbc.queryForObject(
                "select count(*) from hud_market_data where zip_code = '24999'", Integer.class);
        org.assertj.core.api.Assertions.assertThat(after).isEqualTo(before);
    }

    private MockMultipartFile csvFile(String content) {
        return new MockMultipartFile("file", "hud.csv", "text/csv",
                content.getBytes(StandardCharsets.UTF_8));
    }

    private Session createAdmin() throws Exception {
        Session candidate = register("buyer");
        jdbc.update("insert into user_roles (user_id, role_id) values (?, 3) on conflict do nothing",
                UUID.fromString(candidate.id()));
        return login(candidate.email());
    }

    private Session register(String role) throws Exception {
        String email = "admin-test-" + UUID.randomUUID() + "@example.com";
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"password123","firstName":"Admin","lastName":"Test","role":"%s"}
                                """.formatted(email, role)))
                .andExpect(status().isCreated())
                .andReturn();
        return session(result, email);
    }

    private Session login(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(email)))
                .andExpect(status().isOk())
                .andReturn();
        return session(result, email);
    }

    private Session session(MvcResult result, String email) throws Exception {
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return new Session(body.get("accessToken").asText(),
                body.get("user").get("id").asText(), email);
    }

    private String loginBody(String email) {
        return """
                {"email":"%s","password":"password123"}
                """.formatted(email);
    }

    private String createDraftProperty(String ownerToken, String city, String zip) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/properties")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Admin draft property",
                                  "description": "Admin draft test",
                                  "price": 250000.00,
                                  "currency": "USD",
                                  "propertyType": "apartment",
                                  "area": 75.00,
                                  "rooms": 4,
                                  "bedrooms": 2,
                                  "location": {
                                    "zipCode": "%s",
                                    "country": "US",
                                    "region": "VA",
                                    "city": "%s",
                                    "latitude": 37.54810000,
                                    "longitude": -77.45380000
                                  }
                                }
                                """.formatted(zip, city)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText();
    }

    private String createPublishedProperty(String ownerToken, String city, String zip) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/properties")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Admin moderation property",
                                  "description": "Admin test",
                                  "price": 250000.00,
                                  "currency": "USD",
                                  "propertyType": "apartment",
                                  "area": 75.00,
                                  "rooms": 4,
                                  "bedrooms": 2,
                                  "location": {
                                    "zipCode": "%s",
                                    "country": "US",
                                    "region": "VA",
                                    "city": "%s",
                                    "latitude": 37.54810000,
                                    "longitude": -77.45380000
                                  }
                                }
                                """.formatted(zip, city)))
                .andExpect(status().isCreated())
                .andReturn();
        String id = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText();
        mockMvc.perform(post("/api/v1/properties/{id}/publish", id)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk());
        return id;
    }

    private record Session(String token, String id, String email) {}
}
