package com.example.estateestimator.property.controller;

import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.estateestimator.property.dto.PropertyResponse;
import com.example.estateestimator.property.service.PropertyService;

/** Публичное чтение опубликованного объявления (без авторизации). */
@RestController
@RequestMapping("/api/v1/properties")
public class PublicPropertyController {

    private final PropertyService propertyService;

    public PublicPropertyController(PropertyService propertyService) {
        this.propertyService = propertyService;
    }

    @GetMapping("/{id}/public")
    public PropertyResponse getPublished(@PathVariable UUID id) {
        return propertyService.getPublished(id);
    }
}
