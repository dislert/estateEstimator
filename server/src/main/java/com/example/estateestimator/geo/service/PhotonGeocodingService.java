package com.example.estateestimator.geo.service;

import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.example.estateestimator.geo.dto.GeocodeSuggestion;
import com.example.estateestimator.geo.exception.GeocodingProviderException;
import com.example.estateestimator.geo.exception.GeocodingTimeoutException;
import com.example.estateestimator.geo.exception.InvalidGeoQueryException;

import tools.jackson.databind.JsonNode;

/**
 * Прокси к Photon. Наружу отдаём стабильный DTO, а не GeoJSON Photon,
 * чтобы клиент не зависел от формата внешнего сервиса.
 */
@Service
public class PhotonGeocodingService {

    private final RestClient photon;

    public PhotonGeocodingService(RestClient photonRestClient) {
        this.photon = photonRestClient;
    }

    public List<GeocodeSuggestion> search(String query, int limit, String language) {
        String q = normalizeQuery(query);
        int safeLimit = normalizeLimit(limit);
        String lang = normalizeLanguage(language);

        JsonNode root;
        try {
            root = photon.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/api/")
                            .queryParam("q", q)
                            .queryParam("limit", safeLimit)
                            .queryParam("lang", lang)
                            .build())
                    .retrieve()
                    .body(JsonNode.class);
        } catch (ResourceAccessException e) {
            throw providerFailure(e);
        } catch (RestClientException e) {
            throw new GeocodingProviderException("Сервис геокодирования недоступен", e);
        }

        return mapFeatures(root, safeLimit);
    }

    public Optional<GeocodeSuggestion> reverse(double latitude, double longitude, String language) {
        if (latitude < -90 || latitude > 90) {
            throw new InvalidGeoQueryException("Широта должна быть в диапазоне -90..90");
        }
        if (longitude < -180 || longitude > 180) {
            throw new InvalidGeoQueryException("Долгота должна быть в диапазоне -180..180");
        }
        String lang = normalizeLanguage(language);

        JsonNode root;
        try {
            root = photon.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/reverse")
                            .queryParam("lat", latitude)
                            .queryParam("lon", longitude)
                            .queryParam("lang", lang)
                            .build())
                    .retrieve()
                    .body(JsonNode.class);
        } catch (ResourceAccessException e) {
            throw providerFailure(e);
        } catch (RestClientException e) {
            throw new GeocodingProviderException("Сервис геокодирования недоступен", e);
        }

        return mapFeatures(root, 1).stream().findFirst();
    }

    /** Отдельный метод для проверки маппинга Photon GeoJSON без сетевого вызова. */
    static List<GeocodeSuggestion> mapFeatures(JsonNode root, int limit) {
        if (root == null) {
            return List.of();
        }
        JsonNode features = root.path("features");
        if (!features.isArray()) {
            return List.of();
        }

        List<GeocodeSuggestion> result = new ArrayList<>();
        for (JsonNode feature : features) {
            if (result.size() >= limit) {
                break;
            }
            GeocodeSuggestion suggestion = mapFeature(feature);
            if (suggestion != null) {
                result.add(suggestion);
            }
        }
        return result;
    }

    private static GeocodeSuggestion mapFeature(JsonNode feature) {
        JsonNode properties = feature.path("properties");
        JsonNode coordinates = feature.path("geometry").path("coordinates");
        if (!coordinates.isArray() || coordinates.size() < 2) {
            return null;
        }

        double longitude = coordinates.get(0).asDouble(Double.NaN);
        double latitude = coordinates.get(1).asDouble(Double.NaN);
        if (!Double.isFinite(longitude) || !Double.isFinite(latitude)
                || latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) {
            return null;
        }

        String name = text(properties, "name");
        String street = text(properties, "street");
        String houseNumber = text(properties, "housenumber");
        String city = firstNonBlank(properties, "city", "district", "county", "locality");
        String district = text(properties, "district");
        String region = text(properties, "state");
        String zipCode = text(properties, "postcode");
        String country = text(properties, "country");
        String countryCode = text(properties, "countrycode");
        String osmType = text(properties, "osm_type");
        String osmId = text(properties, "osm_id");

        String streetLine = joinNonBlank(" ", street, houseNumber);
        String regionLine = joinNonBlank(" ", region, zipCode);
        String normalizedAddress = joinNonBlank(", ", streetLine, city, regionLine, country);
        if (normalizedAddress == null) {
            normalizedAddress = joinNonBlank(", ", name, city, region, country);
        }

        // Для подписи не дублируем улицу: name уже содержит её в большинстве ответов Photon.
        String labelBase = name != null ? name : streetLine;
        String label = joinNonBlank(", ", labelBase, city, regionLine, country);
        if (label == null) {
            label = normalizedAddress;
        }
        if (label == null) {
            label = "%.6f, %.6f".formatted(latitude, longitude);
        }

        return new GeocodeSuggestion(
                label,
                normalizedAddress,
                name,
                street,
                houseNumber,
                city,
                district,
                region,
                zipCode,
                country,
                countryCode == null ? null : countryCode.toUpperCase(Locale.ROOT),
                latitude,
                longitude,
                osmType,
                osmId);
    }

    private static String normalizeQuery(String query) {
        if (query == null || query.isBlank()) {
            throw new InvalidGeoQueryException("Параметр q обязателен");
        }
        String trimmed = query.trim();
        if (trimmed.length() > 200) {
            throw new InvalidGeoQueryException("Строка поиска не должна превышать 200 символов");
        }
        return trimmed;
    }

    private static int normalizeLimit(int limit) {
        if (limit < 1 || limit > 10) {
            throw new InvalidGeoQueryException("limit должен быть от 1 до 10");
        }
        return limit;
    }

    private static String normalizeLanguage(String language) {
        if (language == null || language.isBlank()) {
            return "en";
        }
        String normalized = language.trim().toLowerCase(Locale.ROOT);
        if (!normalized.matches("[a-z]{2}")) {
            throw new InvalidGeoQueryException("lang должен быть двухбуквенным кодом языка, например en");
        }
        return normalized;
    }

    private static RuntimeException providerFailure(ResourceAccessException e) {
        if (isTimeout(e)) {
            return new GeocodingTimeoutException("Сервис геокодирования не ответил вовремя", e);
        }
        return new GeocodingProviderException("Сервис геокодирования недоступен", e);
    }

    private static boolean isTimeout(Throwable error) {
        Throwable current = error;
        while (current != null) {
            if (current instanceof SocketTimeoutException || current instanceof HttpTimeoutException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        String text = value.asText().trim();
        return text.isEmpty() ? null : text;
    }

    private static String firstNonBlank(JsonNode node, String... fields) {
        for (String field : fields) {
            String value = text(node, field);
            if (value != null) {
                return value;
            }
        }
        return null;
    }

    private static String joinNonBlank(String separator, String... parts) {
        List<String> values = new ArrayList<>();
        for (String part : parts) {
            if (part != null && !part.isBlank()) {
                values.add(part.trim());
            }
        }
        return values.isEmpty() ? null : String.join(separator, values);
    }
}
