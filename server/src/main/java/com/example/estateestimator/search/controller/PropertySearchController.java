package com.example.estateestimator.search.controller;

import java.math.BigDecimal;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.estateestimator.search.dto.PageResponse;
import com.example.estateestimator.search.dto.PropertySearchItem;
import com.example.estateestimator.search.dto.PropertySearchQuery;
import com.example.estateestimator.search.dto.SearchSort;
import com.example.estateestimator.search.service.PropertySearchService;

/**
 * Публичный поиск опубликованных объявлений.
 * Все фильтры необязательны и комбинируются через AND.
 */
@RestController
@RequestMapping("/api/v1/properties")
public class PropertySearchController {

    private final PropertySearchService searchService;

    public PropertySearchController(PropertySearchService searchService) {
        this.searchService = searchService;
    }

    @GetMapping("/search")
    public PageResponse<PropertySearchItem> search(
            @RequestParam(required = false) String country,
            @RequestParam(required = false) String region,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String zipCode,
            @RequestParam(required = false) String propertyType,
            @RequestParam(required = false) String currency,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) BigDecimal minArea,
            @RequestParam(required = false) BigDecimal maxArea,
            @RequestParam(required = false) Integer minRooms,
            @RequestParam(required = false) Integer maxRooms,
            @RequestParam(required = false) Integer minBedrooms,
            @RequestParam(required = false) Integer maxBedrooms,
            @RequestParam(required = false) Double latitude,
            @RequestParam(required = false) Double longitude,
            @RequestParam(required = false) Double radiusKm,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "created_at_desc") String sort) {
        PropertySearchQuery query = new PropertySearchQuery(
                country,
                region,
                city,
                zipCode,
                propertyType,
                currency,
                minPrice,
                maxPrice,
                minArea,
                maxArea,
                minRooms,
                maxRooms,
                minBedrooms,
                maxBedrooms,
                latitude,
                longitude,
                radiusKm,
                page,
                size,
                SearchSort.from(sort));
        return searchService.search(query);
    }
}
