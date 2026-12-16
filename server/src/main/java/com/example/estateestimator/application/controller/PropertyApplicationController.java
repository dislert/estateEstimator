package com.example.estateestimator.application.controller;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.example.estateestimator.application.dto.ApplicationCreateRequest;
import com.example.estateestimator.application.dto.ApplicationResponse;
import com.example.estateestimator.application.dto.ApplicationStatusResponse;
import com.example.estateestimator.application.dto.ApplicationStatusUpdateRequest;
import com.example.estateestimator.application.service.PropertyApplicationService;
import com.example.estateestimator.security.AuthUser;

/** Заявки покупателя на объект и управление их статусами. */
@RestController
@RequestMapping("/api/v1/applications")
public class PropertyApplicationController {

    private final PropertyApplicationService applicationService;

    public PropertyApplicationController(PropertyApplicationService applicationService) {
        this.applicationService = applicationService;
    }

    @PostMapping
    @PreAuthorize("hasRole('BUYER')")
    @ResponseStatus(HttpStatus.CREATED)
    public ApplicationResponse create(@AuthenticationPrincipal AuthUser principal,
                                      @Valid @RequestBody ApplicationCreateRequest request) {
        return applicationService.create(principal.id(), request);
    }

    @GetMapping
    public List<ApplicationResponse> list(@AuthenticationPrincipal AuthUser principal,
                                          @RequestParam(required = false) String role) {
        return applicationService.list(principal.id(), role);
    }

    @GetMapping("/{id}")
    public ApplicationResponse get(@PathVariable UUID id,
                                   @AuthenticationPrincipal AuthUser principal) {
        return applicationService.get(id, principal);
    }

    @GetMapping("/{id}/status")
    public ApplicationStatusResponse status(@PathVariable UUID id,
                                             @AuthenticationPrincipal AuthUser principal) {
        return applicationService.status(id, principal);
    }

    @PatchMapping("/{id}/status")
    public ApplicationResponse updateStatus(@PathVariable UUID id,
                                            @AuthenticationPrincipal AuthUser principal,
                                            @Valid @RequestBody ApplicationStatusUpdateRequest request) {
        return applicationService.updateStatus(id, principal, request);
    }

    @PostMapping("/{id}/cancel")
    public ApplicationResponse cancel(@PathVariable UUID id,
                                      @AuthenticationPrincipal AuthUser principal) {
        return applicationService.cancel(id, principal);
    }
}
