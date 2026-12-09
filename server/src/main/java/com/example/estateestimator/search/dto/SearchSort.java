package com.example.estateestimator.search.dto;

import java.util.Arrays;
import java.util.Locale;

import com.example.estateestimator.search.exception.InvalidSearchQueryException;

/** Белый список сортировок: ORDER BY никогда не собирается из произвольной строки клиента. */
public enum SearchSort {
    CREATED_AT_DESC("created_at_desc", "p.created_at desc"),
    CREATED_AT_ASC("created_at_asc", "p.created_at asc"),
    PRICE_ASC("price_asc", "p.price asc"),
    PRICE_DESC("price_desc", "p.price desc"),
    AREA_ASC("area_asc", "p.area asc"),
    AREA_DESC("area_desc", "p.area desc"),
    BEDROOMS_ASC("bedrooms_asc", "p.bedrooms asc"),
    BEDROOMS_DESC("bedrooms_desc", "p.bedrooms desc"),
    DISTANCE_ASC("distance_asc", null);

    private final String apiValue;
    private final String sql;

    SearchSort(String apiValue, String sql) {
        this.apiValue = apiValue;
        this.sql = sql;
    }

    public String apiValue() {
        return apiValue;
    }

    public String sql(boolean hasGeoFilter) {
        if (this == DISTANCE_ASC) {
            if (!hasGeoFilter) {
                throw new InvalidSearchQueryException(
                        "distance_asc requires latitude, longitude and radiusKm");
            }
            return "distance_meters asc";
        }
        return sql;
    }

    public static SearchSort from(String value) {
        if (value == null || value.isBlank()) {
            return CREATED_AT_DESC;
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        return Arrays.stream(values())
                .filter(sort -> sort.apiValue.equals(normalized))
                .findFirst()
                .orElseThrow(() -> new InvalidSearchQueryException(
                        "Unknown sort value: " + value));
    }
}
