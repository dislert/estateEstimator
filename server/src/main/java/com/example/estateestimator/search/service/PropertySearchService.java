package com.example.estateestimator.search.service;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.example.estateestimator.search.dto.PageResponse;
import com.example.estateestimator.search.dto.PropertySearchItem;
import com.example.estateestimator.search.dto.PropertySearchQuery;
import com.example.estateestimator.search.dto.SearchSort;
import com.example.estateestimator.search.exception.InvalidSearchQueryException;

@Service
public class PropertySearchService {

    private static final Set<String> PROPERTY_TYPES = Set.of("apartment", "house");
    private static final Set<String> CURRENCIES = Set.of("USD", "EUR", "GBP");
    private static final Set<String> COUNTRIES = Set.of("US", "GB", "FR");
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_OFFSET = Integer.MAX_VALUE;

    private final PropertySearchRepositoryPort searchRepository;

    public PropertySearchService(PropertySearchRepositoryPort searchRepository) {
        this.searchRepository = searchRepository;
    }

    public PageResponse<PropertySearchItem> search(PropertySearchQuery rawQuery) {
        return searchRepository.search(normalize(rawQuery));
    }

    PropertySearchQuery normalize(PropertySearchQuery query) {
        if (query == null) {
            throw new InvalidSearchQueryException("Search query is required");
        }
        if (query.page() < 0) {
            throw new InvalidSearchQueryException("page must be >= 0");
        }
        if (query.size() < 1 || query.size() > MAX_PAGE_SIZE) {
            throw new InvalidSearchQueryException("size must be between 1 and " + MAX_PAGE_SIZE);
        }
        if ((long) query.page() * query.size() > MAX_OFFSET) {
            throw new InvalidSearchQueryException("page offset is too large");
        }

        String country = upper(clean(query.country()));
        if (country != null && !COUNTRIES.contains(country)) {
            throw new InvalidSearchQueryException("country must be one of US, GB, FR");
        }

        String propertyType = lower(clean(query.propertyType()));
        if (propertyType != null && !PROPERTY_TYPES.contains(propertyType)) {
            throw new InvalidSearchQueryException("propertyType must be apartment or house");
        }

        String currency = upper(clean(query.currency()));
        if (currency != null && !CURRENCIES.contains(currency)) {
            throw new InvalidSearchQueryException("currency must be one of USD, EUR, GBP");
        }
        boolean hasPriceFilter = query.minPrice() != null || query.maxPrice() != null;
        if (hasPriceFilter && currency == null) {
            currency = "USD";
        }

        validateRange(query.minPrice(), query.maxPrice(), "price");
        validateRange(query.minArea(), query.maxArea(), "area");
        validateIntegerRange(query.minRooms(), query.maxRooms(), "rooms");
        validateIntegerRange(query.minBedrooms(), query.maxBedrooms(), "bedrooms");

        boolean anyGeo = query.latitude() != null || query.longitude() != null || query.radiusKm() != null;
        if (anyGeo && !(query.latitude() != null && query.longitude() != null && query.radiusKm() != null)) {
            throw new InvalidSearchQueryException(
                    "latitude, longitude and radiusKm must be provided together");
        }
        if (query.latitude() != null && (query.latitude() < -90 || query.latitude() > 90)) {
            throw new InvalidSearchQueryException("latitude must be between -90 and 90");
        }
        if (query.longitude() != null && (query.longitude() < -180 || query.longitude() > 180)) {
            throw new InvalidSearchQueryException("longitude must be between -180 and 180");
        }
        if (query.radiusKm() != null && (query.radiusKm() <= 0 || query.radiusKm() > 5000)) {
            throw new InvalidSearchQueryException("radiusKm must be > 0 and <= 5000");
        }

        SearchSort sort = query.sort() == null ? SearchSort.CREATED_AT_DESC : query.sort();
        boolean hasGeo = query.latitude() != null && query.longitude() != null && query.radiusKm() != null;
        if (sort == SearchSort.DISTANCE_ASC && !hasGeo) {
            throw new InvalidSearchQueryException(
                    "distance_asc requires latitude, longitude and radiusKm");
        }

        return new PropertySearchQuery(
                country,
                clean(query.region()),
                clean(query.city()),
                clean(query.zipCode()),
                propertyType,
                currency,
                query.minPrice(),
                query.maxPrice(),
                query.minArea(),
                query.maxArea(),
                query.minRooms(),
                query.maxRooms(),
                query.minBedrooms(),
                query.maxBedrooms(),
                query.latitude(),
                query.longitude(),
                query.radiusKm(),
                query.page(),
                query.size(),
                sort);
    }

    private static void validateRange(BigDecimal min, BigDecimal max, String field) {
        if (min != null && min.signum() < 0) {
            throw new InvalidSearchQueryException("min" + capitalize(field) + " must be >= 0");
        }
        if (max != null && max.signum() < 0) {
            throw new InvalidSearchQueryException("max" + capitalize(field) + " must be >= 0");
        }
        if (min != null && max != null && min.compareTo(max) > 0) {
            throw new InvalidSearchQueryException("min" + capitalize(field)
                    + " must be <= max" + capitalize(field));
        }
    }

    private static void validateIntegerRange(Integer min, Integer max, String field) {
        if (min != null && min < 0) {
            throw new InvalidSearchQueryException("min" + capitalize(field) + " must be >= 0");
        }
        if (max != null && max < 0) {
            throw new InvalidSearchQueryException("max" + capitalize(field) + " must be >= 0");
        }
        if (min != null && max != null && min > max) {
            throw new InvalidSearchQueryException("min" + capitalize(field)
                    + " must be <= max" + capitalize(field));
        }
    }

    private static String capitalize(String value) {
        return value.substring(0, 1).toUpperCase(Locale.ROOT) + value.substring(1);
    }

    private static String clean(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String lower(String value) {
        return value == null ? null : value.toLowerCase(Locale.ROOT);
    }

    private static String upper(String value) {
        return value == null ? null : value.toUpperCase(Locale.ROOT);
    }
}
