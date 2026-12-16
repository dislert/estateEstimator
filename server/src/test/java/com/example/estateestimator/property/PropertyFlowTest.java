package com.example.estateestimator.property;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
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

import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

/**
 * Полный цикл объявления: создание черновика, автосохранение через PUT,
 * загрузка фото, публикация и снятие с публикации.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class PropertyFlowTest {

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
        registry.add("app.s3.public-url", () -> "http://localhost:9000");
    }

    @MockitoBean
    S3Client s3Client;

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    private String register(String role) throws Exception {
        String email = "property-" + UUID.randomUUID() + "@example.com";
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"password123","firstName":"Owner","lastName":"Test","role":"%s"}
                                """.formatted(email, role)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return body.get("accessToken").asText();
    }

    private String propertyBody(String title) {
        return """
                {
                  "title": "%s",
                  "description": "Тестовое объявление",
                  "price": 250000.00,
                  "currency": "USD",
                  "propertyType": "apartment",
                  "area": 85.50,
                  "rooms": 4,
                  "bedrooms": 2,
                  "location": {
                    "zipCode": "23220",
                    "country": "US",
                    "region": "VA",
                    "city": "Richmond",
                    "street": "W Grace St",
                    "houseNumber": "100",
                    "latitude": 37.54810000,
                    "longitude": -77.45380000
                  }
                }
                """.formatted(title);
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private String createDraft(String token) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/properties")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(propertyBody("Cozy apartment")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("draft"))
                .andExpect(jsonPath("$.location.city").value("Richmond"))
                .andExpect(jsonPath("$.location.geocodingSource").value("manual"))
                .andExpect(jsonPath("$.location.normalizedAddress")
                        .value("W Grace St 100, Richmond, VA 23220, US"))
                .andExpect(jsonPath("$.photos", hasSize(0)))
                .andReturn();
        return json(result).get("id").asText();
    }

    @Test
    void fullDraftPhotoPublishLifecycle() throws Exception {
        String token = register("owner");
        String propertyId = createDraft(token);

        // Автосохранение: повторный PUT обновляет ту же запись и не плодит дубликаты
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(put("/api/v1/properties/{id}", propertyId)
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(propertyBody("Updated apartment")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.title").value("Updated apartment"))
                    .andExpect(jsonPath("$.status").value("draft"));
        }
        mockMvc.perform(get("/api/v1/properties/mine")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        MockMultipartFile photo = new MockMultipartFile(
                "file", "photo.png", "image/png", new byte[]{1, 2, 3, 4});
        MvcResult uploadResult = mockMvc.perform(multipart("/api/v1/properties/{id}/photos", propertyId)
                        .file(photo)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.url", startsWith(
                        "http://localhost:9000/estimator/properties/" + propertyId + "/")))
                .andReturn();
        verify(s3Client).putObject(any(PutObjectRequest.class), any(RequestBody.class));

        String photoId = json(uploadResult).get("id").asText();
        mockMvc.perform(get("/api/v1/properties/{id}", propertyId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photos", hasSize(1)))
                .andExpect(jsonPath("$.photos[0].id").value(photoId));

        mockMvc.perform(post("/api/v1/properties/{id}/publish", propertyId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("published"))
                .andExpect(jsonPath("$.photos", hasSize(1)));

        mockMvc.perform(post("/api/v1/properties/{id}/unpublish", propertyId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("archived"));

        mockMvc.perform(delete("/api/v1/properties/{id}/photos/{photoId}", propertyId, photoId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/properties/{id}", propertyId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photos", hasSize(0)));
    }

    @Test
    void publicEndpointExposesOnlyPublishedAndSearchReturnsCoverPhoto() throws Exception {
        String token = register("owner");
        String propertyId = createDraft(token);

        // Черновик не раскрывается публично
        mockMvc.perform(get("/api/v1/properties/{id}/public", propertyId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("property_not_found"))
                .andExpect(jsonPath("$.traceId").isString());

        MockMultipartFile photo = new MockMultipartFile(
                "file", "cover.png", "image/png", new byte[]{1, 2, 3, 4});
        MvcResult uploadResult = mockMvc.perform(multipart("/api/v1/properties/{id}/photos", propertyId)
                        .file(photo)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated())
                .andReturn();
        String photoUrl = json(uploadResult).get("url").asText();

        mockMvc.perform(post("/api/v1/properties/{id}/publish", propertyId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/properties/mine")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].photoUrl").value(photoUrl));

        mockMvc.perform(get("/api/v1/properties/{id}/public", propertyId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(propertyId))
                .andExpect(jsonPath("$.title").value("Cozy apartment"))
                .andExpect(jsonPath("$.description").value("Тестовое объявление"))
                .andExpect(jsonPath("$.status").value("published"))
                .andExpect(jsonPath("$.location.city").value("Richmond"))
                .andExpect(jsonPath("$.photos", hasSize(1)))
                .andExpect(jsonPath("$.photos[0].url").value(photoUrl));

        mockMvc.perform(get("/api/v1/properties/search").param("zipCode", "23220"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(propertyId))
                .andExpect(jsonPath("$.content[0].photoUrl").value(photoUrl));

        mockMvc.perform(post("/api/v1/properties/{id}/unpublish", propertyId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/properties/{id}/public", propertyId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("property_not_found"));
    }

    @Test
    void geocodedLocationStoresProviderMetadata() throws Exception {
        String token = register("owner");
        String propertyId = createDraft(token);

        String body = propertyBody("Geocoded apartment").replace(
                "\"longitude\": -77.45380000",
                "\"longitude\": -77.45380000,"
                        + "\"manuallyEntered\": false,"
                        + "\"normalizedAddress\": \"100 West Grace Street, Richmond, Virginia 23220, United States\","
                        + "\"district\": \"Monroe Ward\","
                        + "\"geocodingSource\": \"photon\"");

        mockMvc.perform(put("/api/v1/properties/{id}", propertyId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.location.geocodingSource").value("photon"))
                .andExpect(jsonPath("$.location.district").value("Monroe Ward"))
                .andExpect(jsonPath("$.location.normalizedAddress")
                        .value("100 West Grace Street, Richmond, Virginia 23220, United States"))
                .andExpect(jsonPath("$.location.geocodedAt").isString());
    }

    @Test
    void validationRejectsInvalidFields() throws Exception {        String token = register("owner");

        mockMvc.perform(post("/api/v1/properties")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(propertyBody("")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("validation_error"))
                .andExpect(jsonPath("$.fieldErrors.title").isString());

        mockMvc.perform(post("/api/v1/properties")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(propertyBody("Bad bedrooms").replace("\"bedrooms\": 2", "\"bedrooms\": 5")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.bedrooms").isString());

        mockMvc.perform(post("/api/v1/properties")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(propertyBody("Bad currency").replace("\"USD\"", "\"JPY\"")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.currency").isString());
    }

    @Test
    void buyerCannotCreatePropertyAndOtherOwnerCannotRead() throws Exception {
        String ownerToken = register("owner");
        String propertyId = createDraft(ownerToken);
        String buyerToken = register("buyer");
        String otherOwnerToken = register("owner");

        mockMvc.perform(post("/api/v1/properties")
                        .header("Authorization", "Bearer " + buyerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(propertyBody("Buyer property")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/properties/{id}", propertyId)
                        .header("Authorization", "Bearer " + otherOwnerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("property_access_denied"));
    }

    @Test
    void onlyOwnerCanEditPublishAndManageOwnedProperties() throws Exception {
        String owner = register("owner");
        String otherOwner = register("owner");
        String buyer = register("buyer");
        String propertyId = createDraft(owner);

        mockMvc.perform(put("/api/v1/properties/{id}", propertyId)
                        .header("Authorization", "Bearer " + otherOwner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(propertyBody("Hijacked title")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("property_access_denied"));

        mockMvc.perform(post("/api/v1/properties/{id}/publish", propertyId)
                        .header("Authorization", "Bearer " + otherOwner))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("property_access_denied"));

        mockMvc.perform(delete("/api/v1/properties/{id}/photos/{photoId}",
                        propertyId, UUID.randomUUID())
                        .header("Authorization", "Bearer " + otherOwner))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("property_access_denied"));

        mockMvc.perform(put("/api/v1/properties/{id}", propertyId)
                        .header("Authorization", "Bearer " + buyer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(propertyBody("Buyer edit")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("forbidden"));

        mockMvc.perform(get("/api/v1/properties/mine")
                        .header("Authorization", "Bearer " + buyer))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/properties/{id}", propertyId)
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(propertyBody("Owner edited title")
                                .replace("\"price\": 250000.00", "\"price\": 275000.00")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(propertyId))
                .andExpect(jsonPath("$.title").value("Owner edited title"))
                .andExpect(jsonPath("$.price").value(275000.00));
    }

    @Test
    void unpublishDraftReturnsConflictAndInvalidPhotoTypeReturnsBadRequest() throws Exception {
        String token = register("owner");
        String propertyId = createDraft(token);

        mockMvc.perform(post("/api/v1/properties/{id}/unpublish", propertyId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("invalid_property_status"));

        MockMultipartFile text = new MockMultipartFile(
                "file", "note.txt", "text/plain", "not an image".getBytes());
        mockMvc.perform(multipart("/api/v1/properties/{id}/photos", propertyId)
                        .file(text)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_photo"));
    }
}
