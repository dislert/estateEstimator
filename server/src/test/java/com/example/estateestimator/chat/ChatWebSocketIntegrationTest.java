package com.example.estateestimator.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.messaging.simp.user.SimpUser;
import org.springframework.messaging.simp.user.SimpUserRegistry;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import software.amazon.awssdk.services.s3.S3Client;

/**
 * Интеграционный тест STOMP over WebSocket: аутентификация JWT в CONNECT,
 * доставка сообщений в /topic/chats/{id}, персональные уведомления и проверка прав.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers(disabledWithoutDocker = true)
class ChatWebSocketIntegrationTest {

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

    @Value("${local.server.port}")
    int port;

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    SimpUserRegistry userRegistry;

    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    void deliversBroadcastsNotificationsAndPersistsMessages() throws Exception {
        Session owner = register("owner");
        Session buyer = register("buyer");
        String propertyId = createPublishedProperty(owner.token());
        JsonNode application = createApplication(buyer.token(), propertyId);
        String chatId = application.get("chatId").asText();

        try (StompClient ownerWs = connect(owner.token());
             StompClient buyerWs = connect(buyer.token())) {
            ownerWs.send("SUBSCRIBE", headers(
                    "id", "topic-owner",
                    "destination", "/topic/chats/" + chatId,
                    "ack", "auto"), null);
            ownerWs.send("SUBSCRIBE", headers(
                    "id", "notify-owner",
                    "destination", "/user/queue/chat-notifications",
                    "ack", "auto"), null);
            buyerWs.send("SUBSCRIBE", headers(
                    "id", "topic-buyer",
                    "destination", "/topic/chats/" + chatId,
                    "ack", "auto"), null);
            awaitSubscriptions(buyer.id(), 1);
            awaitSubscriptions(owner.id(), 2);

            String wsBody = "{\"text\":\"Hello via STOMP\"}";
            buyerWs.send("SEND", headers(
                    "destination", "/app/chats/" + chatId + "/send",
                    "content-type", "application/json",
                    "content-length", String.valueOf(wsBody.getBytes(StandardCharsets.UTF_8).length)),
                    wsBody);

            Frame ownerMessage = ownerWs.await(frame -> "MESSAGE".equals(frame.command())
                    && ("/topic/chats/" + chatId).equals(frame.header("destination")), Duration.ofSeconds(5));
            JsonNode message = objectMapper.readTree(ownerMessage.body());
            assertThat(message.get("text").asText()).isEqualTo("Hello via STOMP");
            assertThat(message.get("chatId").asText()).isEqualTo(chatId);
            assertThat(message.get("senderId").asText()).isEqualTo(buyer.id());
            assertThat(message.get("isRead").asBoolean()).isFalse();

            Frame buyerMessage = buyerWs.await(frame -> "MESSAGE".equals(frame.command())
                    && ("/topic/chats/" + chatId).equals(frame.header("destination")), Duration.ofSeconds(5));
            assertThat(objectMapper.readTree(buyerMessage.body()).get("text").asText())
                    .isEqualTo("Hello via STOMP");

            Frame notification = ownerWs.await(frame -> "MESSAGE".equals(frame.command())
                    && "/user/queue/chat-notifications".equals(frame.header("destination")),
                    Duration.ofSeconds(5));
            assertThat(objectMapper.readTree(notification.body()).get("text").asText())
                    .isEqualTo("Hello via STOMP");

            // Сообщение сохранено в БД и доступно через REST
            HttpResponse<String> history = request("GET",
                    "/api/v1/chats/" + chatId + "/messages?page=0&size=10", null, owner.token());
            assertThat(history.statusCode()).isEqualTo(200);
            JsonNode historyBody = objectMapper.readTree(history.body());
            assertThat(historyBody.get("content").size()).isEqualTo(1);
            assertThat(historyBody.get("content").get(0).get("text").asText())
                    .isEqualTo("Hello via STOMP");

            // HTTP-отправка тоже приходит в WebSocket подписчикам
            HttpResponse<String> restSend = request("POST", "/api/v1/chats/" + chatId + "/messages",
                    "{\"text\":\"REST reply\"}", owner.token());
            assertThat(restSend.statusCode()).isEqualTo(201);
            Frame restMessage = buyerWs.await(frame -> "MESSAGE".equals(frame.command())
                    && "REST reply".equals(readTextOrEmpty(frame.body())), Duration.ofSeconds(5));
            JsonNode restJson = objectMapper.readTree(restMessage.body());
            assertThat(restJson.get("text").asText()).isEqualTo("REST reply");
            assertThat(restJson.get("senderId").asText()).isEqualTo(owner.id());
        }
    }

    @Test
    void rejectsBadTokenSubscriptionAndNonParticipantSend() throws Exception {
        Session owner = register("owner");
        Session buyer = register("buyer");
        Session stranger = register("buyer");
        String propertyId = createPublishedProperty(owner.token());
        String chatId = createApplication(buyer.token(), propertyId).get("chatId").asText();

        // Невалидный JWT при CONNECT: соединение должно быть закрыто или получить ERROR
        try (StompClient invalid = connectRaw("invalid.jwt.token")) {
            invalid.send("CONNECT", headers(
                    "accept-version", "1.2",
                    "host", "localhost",
                    "Authorization", "Bearer invalid.jwt.token"), null);
            assertRejected(invalid);
        }

        // Посторонний не может подписаться на чужой диалог
        try (StompClient strangerWs = connect(stranger.token())) {
            strangerWs.send("SUBSCRIBE", headers(
                    "id", "forbidden-sub",
                    "destination", "/topic/chats/" + chatId,
                    "ack", "auto"), null);
            assertRejected(strangerWs);
        }

        // Посторонний не может отправить сообщение в чужой диалог, сообщение не сохраняется
        try (StompClient strangerWs = connect(stranger.token())) {
            String body = "{\"text\":\"Intrusion\"}";
            strangerWs.send("SEND", headers(
                    "destination", "/app/chats/" + chatId + "/send",
                    "content-type", "application/json",
                    "content-length", String.valueOf(body.getBytes(StandardCharsets.UTF_8).length)),
                    body);
            assertRejected(strangerWs);
        }

        // Нельзя отправлять напрямую в broker-топик в обход /app и сохранения в БД
        try (StompClient ownerWs = connect(owner.token())) {
            String body = "{\"text\":\"Bypass\"}";
            ownerWs.send("SEND", headers(
                    "destination", "/topic/chats/" + chatId,
                    "content-type", "application/json",
                    "content-length", String.valueOf(body.getBytes(StandardCharsets.UTF_8).length)),
                    body);
            assertRejected(ownerWs);
        }

        HttpResponse<String> history = request("GET",
                "/api/v1/chats/" + chatId + "/messages?page=0&size=10", null, owner.token());
        assertThat(history.statusCode()).isEqualTo(200);
        assertThat(objectMapper.readTree(history.body()).get("content").size()).isZero();
    }

    private void awaitSubscriptions(String userId, int expected) throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        while (System.nanoTime() < deadline) {
            SimpUser user = userRegistry.getUser(userId);
            if (user != null && user.getSessions().stream()
                    .anyMatch(session -> session.getSubscriptions().size() >= expected)) {
                return;
            }
            Thread.sleep(25);
        }
        throw new AssertionError("Не дождались регистрации STOMP-подписок: user=" + userId
                + ", expected=" + expected + ", registry=" + userRegistry.getUsers());
    }

    private void assertRejected(StompClient client) throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        while (System.nanoTime() < deadline) {
            Frame frame = client.pop(Duration.ofMillis(100));
            if (frame != null) {
                assertThat(frame.command()).as("ожидали ERROR, получили %s", frame).isEqualTo("ERROR");
                return;
            }
            if (client.isClosed()) {
                return;
            }
        }
        throw new AssertionError("Не дождались ERROR-фрейма или закрытия WebSocket");
    }

    private String readTextOrEmpty(String body) {
        try {
            return objectMapper.readTree(body).path("text").asText("");
        } catch (Exception e) {
            return "";
        }
    }

    private Map<String, String> headers(String... pairs) {
        Map<String, String> headers = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            headers.put(pairs[i], pairs[i + 1]);
        }
        return headers;
    }

    private StompClient connect(String token) throws Exception {
        StompClient client = connectRaw(token);
        client.send("CONNECT", headers(
                "accept-version", "1.2",
                "host", "localhost",
                "Authorization", "Bearer " + token), null);
        Frame frame = client.await(f -> "CONNECTED".equals(f.command()) || "ERROR".equals(f.command()),
                Duration.ofSeconds(5));
        assertThat(frame.command()).as("STOMP CONNECT frame: %s", frame).isEqualTo("CONNECTED");
        return client;
    }

    private StompClient connectRaw(String token) throws Exception {
        StompClient client = new StompClient();
        client.ws = http.newWebSocketBuilder()
                .subprotocols("v12.stomp")
                .buildAsync(URI.create("ws://localhost:" + port + "/ws/chat"), client)
                .get(5, TimeUnit.SECONDS);
        return client;
    }

    private HttpResponse<String> request(String method, String path, String body, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            builder.header("Content-Type", "application/json");
            builder.method(method, HttpRequest.BodyPublishers.ofString(body));
        } else {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        }
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private Session register(String role) throws Exception {
        String email = "ws-" + UUID.randomUUID() + "@example.com";
        String body = """
                {"email":"%s","password":"password123","firstName":"Ws","lastName":"User","role":"%s"}
                """.formatted(email, role);
        HttpResponse<String> response = request("POST", "/api/v1/auth/register", body, null);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        JsonNode json = objectMapper.readTree(response.body());
        return new Session(json.get("accessToken").asText(), json.get("user").get("id").asText(), email);
    }

    private String createPublishedProperty(String ownerToken) throws Exception {
        String body = """
                {
                  "title": "WS test property",
                  "description": "WebSocket test",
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
        HttpResponse<String> created = request("POST", "/api/v1/properties", body, ownerToken);
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        String id = objectMapper.readTree(created.body()).get("id").asText();
        HttpResponse<String> published = request("POST", "/api/v1/properties/" + id + "/publish", null, ownerToken);
        assertThat(published.statusCode()).as(published.body()).isEqualTo(200);
        return id;
    }

    private JsonNode createApplication(String buyerToken, String propertyId) throws Exception {
        String body = """
                {"propertyId":"%s","message":"WS application"}
                """.formatted(propertyId);
        HttpResponse<String> created = request("POST", "/api/v1/applications", body, buyerToken);
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        return objectMapper.readTree(created.body());
    }

    private record Session(String token, String id, String email) {}

    private record Frame(String command, Map<String, String> headers, String body) {
        String header(String name) {
            return headers.get(name);
        }
    }

    private static final class StompClient implements WebSocket.Listener, AutoCloseable {
        private WebSocket ws;
        private final BlockingQueue<Frame> frames = new LinkedBlockingQueue<>();
        private final List<Frame> pending = new ArrayList<>();
        private final StringBuilder buffer = new StringBuilder();
        private final java.util.concurrent.CountDownLatch closedLatch =
                new java.util.concurrent.CountDownLatch(1);

        @Override
        public void onOpen(WebSocket webSocket) {
            webSocket.request(1);
        }

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            synchronized (buffer) {
                buffer.append(data);
                int idx;
                while ((idx = buffer.indexOf("\0")) >= 0) {
                    String raw = buffer.substring(0, idx);
                    buffer.delete(0, idx + 1);
                    frames.offer(parse(raw));
                }
            }
            webSocket.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            closedLatch.countDown();
            return WebSocket.Listener.super.onClose(webSocket, statusCode, reason);
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            // ошибки закрытия ожидаются в тестах негативных сценариев
            closedLatch.countDown();
        }

        boolean isClosed() {
            return closedLatch.getCount() == 0;
        }

        Frame pop(Duration timeout) throws InterruptedException {
            return frames.poll(timeout.toNanos(), TimeUnit.NANOSECONDS);
        }

        private static Frame parse(String raw) {
            String normalized = raw.replace("\r\n", "\n");
            int split = normalized.indexOf("\n\n");
            String head = split >= 0 ? normalized.substring(0, split) : normalized;
            String body = split >= 0 ? normalized.substring(split + 2) : "";
            String[] lines = head.split("\n", -1);
            String command = lines.length > 0 ? lines[0].trim() : "";
            Map<String, String> headers = new LinkedHashMap<>();
            for (int i = 1; i < lines.length; i++) {
                int colon = lines[i].indexOf(':');
                if (colon > 0) {
                    headers.put(lines[i].substring(0, colon).trim(), lines[i].substring(colon + 1).trim());
                }
            }
            return new Frame(command, headers, body);
        }

        void send(String command, Map<String, String> headers, String body) {
            StringBuilder frame = new StringBuilder(command).append('\n');
            headers.forEach((k, v) -> frame.append(k).append(':').append(v).append('\n'));
            frame.append('\n');
            if (body != null) {
                frame.append(body);
            }
            frame.append('\0');
            ws.sendText(frame.toString(), true).join();
        }

        Frame await(Predicate<Frame> predicate, Duration timeout) throws InterruptedException {
            synchronized (pending) {
                var iterator = pending.iterator();
                while (iterator.hasNext()) {
                    Frame frame = iterator.next();
                    if (predicate.test(frame)) {
                        iterator.remove();
                        return frame;
                    }
                }
            }
            long deadline = System.nanoTime() + timeout.toNanos();
            while (System.nanoTime() < deadline) {
                long remaining = deadline - System.nanoTime();
                Frame frame = frames.poll(Math.max(1, Math.min(remaining, TimeUnit.MILLISECONDS.toNanos(200))),
                        TimeUnit.NANOSECONDS);
                if (frame == null) {
                    continue;
                }
                if (predicate.test(frame)) {
                    return frame;
                }
                synchronized (pending) {
                    pending.add(frame);
                }
            }
            synchronized (pending) {
                List<Frame> seen = new ArrayList<>(pending);
                seen.addAll(frames);
                throw new AssertionError("Не дождались STOMP-фрейма, осталось в очереди: "
                        + seen.stream().map(Frame::command).toList());
            }
        }

        @Override
        public void close() {
            if (ws != null) {
                try {
                    ws.sendClose(WebSocket.NORMAL_CLOSURE, "bye").get(2, TimeUnit.SECONDS);
                } catch (Exception ignored) {
                    ws.abort();
                }
            }
        }
    }
}
