package com.example.estateestimator.application;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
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
class ApplicationChatIntegrationTest {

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
    void createsApplicationWithChatAndProtectsParticipants() throws Exception {
        String owner = register("owner");
        String buyer = register("buyer");
        String stranger = register("buyer");
        String propertyId = createPublishedProperty(owner);

        MvcResult created = mockMvc.perform(post("/api/v1/applications")
                        .header("Authorization", "Bearer " + buyer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"propertyId":"%s","message":"Hello, I am interested in this apartment."}
                                """.formatted(propertyId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("new"))
                .andExpect(jsonPath("$.propertyId").value(propertyId))
                .andExpect(jsonPath("$.propertyTitle").value("Application test property"))
                .andExpect(jsonPath("$.chatId").isString())
                .andReturn();
        JsonNode createdBody = json(created);
        String applicationId = createdBody.get("id").asText();
        String chatId = createdBody.get("chatId").asText();

        // Повторная активная заявка не создаёт дубликат
        mockMvc.perform(post("/api/v1/applications")
                        .header("Authorization", "Bearer " + buyer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"propertyId":"%s","message":"Duplicate"}
                                """.formatted(propertyId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("active_application_exists"));

        mockMvc.perform(get("/api/v1/applications")
                        .header("Authorization", "Bearer " + buyer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(get("/api/v1/applications")
                        .header("Authorization", "Bearer " + owner)
                        .param("role", "owner"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        // Посторонний пользователь не видит ни заявку, ни чат
        mockMvc.perform(get("/api/v1/applications/{id}", applicationId)
                        .header("Authorization", "Bearer " + stranger))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("application_access_denied"));
        mockMvc.perform(get("/api/v1/chats/{id}/messages", chatId)
                        .header("Authorization", "Bearer " + stranger))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("chat_access_denied"));

        // Владелец меняет статус, покупатель видит актуальный статус
        mockMvc.perform(patch("/api/v1/applications/{id}/status", applicationId)
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"in_progress\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("in_progress"));
        mockMvc.perform(get("/api/v1/applications/{id}/status", applicationId)
                        .header("Authorization", "Bearer " + buyer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("in_progress"));

        mockMvc.perform(patch("/api/v1/applications/{id}/status", applicationId)
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"new\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("invalid_application_status"));

        // Сообщения, история, прочтение
        mockMvc.perform(post("/api/v1/chats/{id}/messages", chatId)
                        .header("Authorization", "Bearer " + buyer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"Hello from buyer\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.text").value("Hello from buyer"))
                .andExpect(jsonPath("$.isRead").value(false));

        mockMvc.perform(get("/api/v1/chats/{id}/messages", chatId)
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].text").value("Hello from buyer"))
                .andExpect(jsonPath("$.content[0].isRead").value(false));

        mockMvc.perform(get("/api/v1/chats/{id}", chatId)
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.propertyTitle").value("Application test property"))
                .andExpect(jsonPath("$.unreadCount").value(1));

        mockMvc.perform(post("/api/v1/chats/{id}/read", chatId)
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.markedCount").value(1))
                .andExpect(jsonPath("$.readAt").isString());

        mockMvc.perform(get("/api/v1/chats/{id}/messages", chatId)
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].isRead").value(true))
                .andExpect(jsonPath("$.content[0].readAt").isString());

        mockMvc.perform(post("/api/v1/chats/{id}/messages", chatId)
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"Reply from owner\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/chats/{id}/messages", chatId)
                        .header("Authorization", "Bearer " + buyer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].text").value("Hello from buyer"))
                .andExpect(jsonPath("$.content[1].text").value("Reply from owner"))
                .andExpect(jsonPath("$.content[1].isRead").value(false));

        mockMvc.perform(get("/api/v1/chats")
                        .header("Authorization", "Bearer " + buyer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(chatId))
                .andExpect(jsonPath("$[0].propertyTitle").value("Application test property"))
                .andExpect(jsonPath("$[0].unreadCount").value(1))
                .andExpect(jsonPath("$[0].lastMessage.text").value("Reply from owner"));

        // Покупатель отменяет незавершённую заявку; чат переиспользуется новой заявкой
        mockMvc.perform(post("/api/v1/applications/{id}/cancel", applicationId)
                        .header("Authorization", "Bearer " + buyer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("cancelled"));

        mockMvc.perform(get("/api/v1/applications/{id}/status", applicationId)
                        .header("Authorization", "Bearer " + buyer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("cancelled"));

        mockMvc.perform(patch("/api/v1/applications/{id}/status", applicationId)
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"in_progress\"}"))
                .andExpect(status().isConflict());

        MvcResult second = mockMvc.perform(post("/api/v1/applications")
                        .header("Authorization", "Bearer " + buyer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"propertyId":"%s","message":"Second attempt"}
                                """.formatted(propertyId)))
                .andExpect(status().isCreated())
                .andReturn();
        org.assertj.core.api.Assertions.assertThat(json(second).get("chatId").asText())
                .isEqualTo(chatId);
    }

    @Test
    void validatesChatPaginationAndProtectsParticipantActions() throws Exception {
        String owner = register("owner");
        String buyer = register("buyer");
        String stranger = register("buyer");
        String propertyId = createPublishedProperty(owner);

        mockMvc.perform(get("/api/v1/applications")
                        .param("role", "admin")
                        .header("Authorization", "Bearer " + buyer))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_application"));

        MvcResult created = mockMvc.perform(post("/api/v1/applications")
                        .header("Authorization", "Bearer " + buyer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"propertyId":"%s","message":"Valid application"}
                                """.formatted(propertyId)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode body = json(created);
        String applicationId = body.get("id").asText();
        String chatId = body.get("chatId").asText();

        // Чужой пользователь не может читать, писать и отмечать прочитанным
        mockMvc.perform(get("/api/v1/chats/{id}", chatId)
                        .header("Authorization", "Bearer " + stranger))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("chat_access_denied"));
        mockMvc.perform(post("/api/v1/chats/{id}/messages", chatId)
                        .header("Authorization", "Bearer " + stranger)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"Intrusion\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("chat_access_denied"));
        mockMvc.perform(post("/api/v1/chats/{id}/read", chatId)
                        .header("Authorization", "Bearer " + stranger))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("chat_access_denied"));

        // Ролевые ограничения на действия по заявке
        mockMvc.perform(patch("/api/v1/applications/{id}/status", applicationId)
                        .header("Authorization", "Bearer " + buyer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"closed\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("application_access_denied"));
        mockMvc.perform(post("/api/v1/applications/{id}/cancel", applicationId)
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("application_access_denied"));

        // Валидация сообщения
        mockMvc.perform(post("/api/v1/chats/{id}/messages", chatId)
                        .header("Authorization", "Bearer " + buyer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("validation_error"))
                .andExpect(jsonPath("$.fieldErrors.text").isString());
        mockMvc.perform(post("/api/v1/chats/{id}/messages", chatId)
                        .header("Authorization", "Bearer " + buyer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"" + "x".repeat(5001) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("validation_error"))
                .andExpect(jsonPath("$.fieldErrors.text").isString());

        // Пагинация и порядок истории переписки
        for (String[] message : new String[][]{
                {"buyer", "First message"},
                {"owner", "Second message"},
                {"buyer", "Third message"}}) {
            String token = "buyer".equals(message[0]) ? buyer : owner;
            mockMvc.perform(post("/api/v1/chats/{id}/messages", chatId)
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"text\":\"" + message[1] + "\"}"))
                    .andExpect(status().isCreated());
        }

        mockMvc.perform(get("/api/v1/chats/{id}/messages", chatId)
                        .header("Authorization", "Bearer " + buyer)
                        .param("page", "0")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].text").value("First message"))
                .andExpect(jsonPath("$.content[1].text").value("Second message"))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.last").value(false));

        mockMvc.perform(get("/api/v1/chats/{id}/messages", chatId)
                        .header("Authorization", "Bearer " + buyer)
                        .param("page", "1")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].text").value("Third message"))
                .andExpect(jsonPath("$.first").value(false))
                .andExpect(jsonPath("$.last").value(true));

        mockMvc.perform(get("/api/v1/chats/{id}/messages", chatId)
                        .header("Authorization", "Bearer " + buyer)
                        .param("page", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_chat_request"));
        mockMvc.perform(get("/api/v1/chats/{id}/messages", chatId)
                        .header("Authorization", "Bearer " + buyer)
                        .param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_chat_request"));
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private String register(String role) throws Exception {
        String email = "application-" + UUID.randomUUID() + "@example.com";
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"password123","firstName":"App","lastName":"User","role":"%s"}
                                """.formatted(email, role)))
                .andExpect(status().isCreated())
                .andReturn();
        return json(result).get("accessToken").asText();
    }

    private String createPublishedProperty(String ownerToken) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/properties")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Application test property",
                                  "description": "Applications and chat",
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
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String id = json(created).get("id").asText();
        mockMvc.perform(post("/api/v1/properties/{id}/publish", id)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk());
        return id;
    }
}
