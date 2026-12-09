package com.example.estateestimator.search;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
class PropertySearchIntegrationTest {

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
    void filtersPaginationGeoAndSortingWork() throws Exception {
        String token = registerOwner();
        createPublished(token, "Cheap apartment", "apartment", "200000.00", "60.00", 3, 1,
                "Richmond", "VA", "23220", 37.5481, -77.4538);
        createPublished(token, "Expensive house", "house", "400000.00", "150.00", 6, 3,
                "Richmond", "VA", "23220", 37.5580, -77.4700);
        createPublished(token, "Mid apartment", "apartment", "300000.00", "85.00", 4, 2,
                "Norfolk", "VA", "23510", 36.8508, -76.2859);
        createDraft(token, "Draft apartment", "apartment", "100000.00", "50.00", 2, 1,
                "Richmond", "VA", "23220", 37.5400, -77.4400);

        // Пагинация и сортировка по цене; черновик не должен попадать в выдачу
        mockMvc.perform(get("/api/v1/properties/search")
                        .param("page", "0")
                        .param("size", "2")
                        .param("sort", "price_asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.first").value(true))
                .andExpect(jsonPath("$.last").value(false))
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].id").isString())
                .andExpect(jsonPath("$.content[0].title").value("Cheap apartment"))
                .andExpect(jsonPath("$.content[0].latitude").isNumber())
                .andExpect(jsonPath("$.content[0].createdAt").isString())
                .andExpect(jsonPath("$.content[1].title").value("Mid apartment"));

        mockMvc.perform(get("/api/v1/properties/search")
                        .param("page", "1")
                        .param("size", "2")
                        .param("sort", "price_asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Expensive house"))
                .andExpect(jsonPath("$.last").value(true));

        // Каждый фильтр отдельно
        expectTotal("/api/v1/properties/search?propertyType=apartment", 2);
        expectTotal("/api/v1/properties/search?minPrice=250000&maxPrice=350000", 1);
        expectTotal("/api/v1/properties/search?minArea=100&maxArea=200", 1);
        expectTotal("/api/v1/properties/search?minRooms=4&maxRooms=4&minBedrooms=2", 1);
        expectTotal("/api/v1/properties/search?city=richmond", 2);
        expectTotal("/api/v1/properties/search?country=US&region=VA&zipCode=23220", 2);

        // PostGIS: 20 км вокруг Ричмонда, Norfolk не попадает
        mockMvc.perform(get("/api/v1/properties/search")
                        .param("latitude", "37.5481")
                        .param("longitude", "-77.4538")
                        .param("radiusKm", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].distanceMeters").isNumber());

        // Комбинация фильтров
        mockMvc.perform(get("/api/v1/properties/search")
                        .param("propertyType", "apartment")
                        .param("minBedrooms", "2")
                        .param("maxPrice", "350000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Mid apartment"));

        // Сортировки
        mockMvc.perform(get("/api/v1/properties/search").param("sort", "price_desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].title").value("Expensive house"));
        mockMvc.perform(get("/api/v1/properties/search")
                        .param("latitude", "37.5481")
                        .param("longitude", "-77.4538")
                        .param("radiusKm", "20")
                        .param("sort", "distance_asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].title").value("Cheap apartment"));

        // Невалидные параметры
        mockMvc.perform(get("/api/v1/properties/search").param("sort", "unknown"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_search_query"));
        mockMvc.perform(get("/api/v1/properties/search")
                        .param("latitude", "37.5")
                        .param("longitude", "-77.4"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_search_query"));
        mockMvc.perform(get("/api/v1/properties/search").param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_search_query"));
    }

    private void expectTotal(String path, int total) throws Exception {
        mockMvc.perform(get(path))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(total));
    }

    private String registerOwner() throws Exception {
        String email = "search-" + UUID.randomUUID() + "@example.com";
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"password123","firstName":"Search","lastName":"Owner","role":"owner"}
                                """.formatted(email)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private String createPublished(String token, String title, String type, String price, String area,
                                   int rooms, int bedrooms, String city, String region, String zip,
                                   double latitude, double longitude) throws Exception {
        String id = create(token, title, type, price, area, rooms, bedrooms,
                city, region, zip, latitude, longitude);
        mockMvc.perform(post("/api/v1/properties/{id}/publish", id)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        return id;
    }

    private String createDraft(String token, String title, String type, String price, String area,
                               int rooms, int bedrooms, String city, String region, String zip,
                               double latitude, double longitude) throws Exception {
        return create(token, title, type, price, area, rooms, bedrooms,
                city, region, zip, latitude, longitude);
    }

    private String create(String token, String title, String type, String price, String area,
                          int rooms, int bedrooms, String city, String region, String zip,
                          double latitude, double longitude) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/properties")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "%s",
                                  "description": "Search test",
                                  "price": %s,
                                  "currency": "USD",
                                  "propertyType": "%s",
                                  "area": %s,
                                  "rooms": %d,
                                  "bedrooms": %d,
                                  "location": {
                                    "zipCode": "%s",
                                    "country": "US",
                                    "region": "%s",
                                    "city": "%s",
                                    "latitude": %s,
                                    "longitude": %s
                                  }
                                }
                                """.formatted(title, price, type, area, rooms, bedrooms,
                                zip, region, city, latitude, longitude)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return body.get("id").asText();
    }
}
