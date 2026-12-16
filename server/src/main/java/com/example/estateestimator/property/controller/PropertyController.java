package com.example.estateestimator.property.controller;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.example.estateestimator.property.dto.PhotoResponse;
import com.example.estateestimator.property.dto.PropertyRequest;
import com.example.estateestimator.property.dto.PropertyResponse;
import com.example.estateestimator.property.dto.PropertySummaryResponse;
import com.example.estateestimator.property.service.PropertyPhotoService;
import com.example.estateestimator.property.service.PropertyService;
import com.example.estateestimator.rental.dto.RentalEstimateResponse;
import com.example.estateestimator.security.AuthUser;
import com.example.estateestimator.yield.dto.GrossYieldResponse;

/**
 * Управление объявлениями владельца: черновик -> публикация -> снятие с публикации.
 * PUT используется и для автосохранения: он идемпотентен и не создаёт новые записи.
 */
@RestController
@RequestMapping("/api/v1/properties")
@PreAuthorize("hasAnyRole('OWNER','ADMIN')")
public class PropertyController {

    private final PropertyService propertyService;
    private final PropertyPhotoService photoService;

    public PropertyController(PropertyService propertyService, PropertyPhotoService photoService) {
        this.propertyService = propertyService;
        this.photoService = photoService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PropertyResponse create(@AuthenticationPrincipal AuthUser principal,
                                   @Valid @RequestBody PropertyRequest request) {
        return propertyService.create(principal.id(), request);
    }

    @GetMapping("/mine")
    public List<PropertySummaryResponse> mine(@AuthenticationPrincipal AuthUser principal) {
        return propertyService.listOwned(principal.id());
    }

    @GetMapping("/{id}")
    public PropertyResponse get(@PathVariable UUID id,
                                @AuthenticationPrincipal AuthUser principal) {
        return propertyService.get(id, principal);
    }

    @GetMapping("/{id}/rent-estimate")
    public RentalEstimateResponse rentEstimate(@PathVariable UUID id,
                                               @AuthenticationPrincipal AuthUser principal) {
        return propertyService.estimateRent(id, principal);
    }

    @GetMapping("/{id}/gross-yield")
    public GrossYieldResponse grossYield(@PathVariable UUID id,
                                         @AuthenticationPrincipal AuthUser principal) {
        return propertyService.estimateGrossYield(id, principal);
    }

    /** Полное обновление/автосохранение существующего черновика. */
    @PutMapping("/{id}")
    public PropertyResponse update(@PathVariable UUID id,
                                   @AuthenticationPrincipal AuthUser principal,
                                   @Valid @RequestBody PropertyRequest request) {
        return propertyService.update(id, principal, request);
    }

    @PostMapping("/{id}/publish")
    public PropertyResponse publish(@PathVariable UUID id,
                                    @AuthenticationPrincipal AuthUser principal) {
        return propertyService.publish(id, principal);
    }

    @PostMapping("/{id}/unpublish")
    public PropertyResponse unpublish(@PathVariable UUID id,
                                      @AuthenticationPrincipal AuthUser principal) {
        return propertyService.unpublish(id, principal);
    }

    @PostMapping(value = "/{id}/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public PhotoResponse uploadPhoto(@PathVariable UUID id,
                                     @RequestPart("file") MultipartFile file,
                                     @AuthenticationPrincipal AuthUser principal) {
        return photoService.upload(id, file, principal);
    }

    @DeleteMapping("/{id}/photos/{photoId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePhoto(@PathVariable UUID id,
                            @PathVariable UUID photoId,
                            @AuthenticationPrincipal AuthUser principal) {
        photoService.delete(id, photoId, principal);
    }
}
