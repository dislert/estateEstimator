package com.example.estateestimator.admin.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.example.estateestimator.admin.dto.AdminPropertyResponse;
import com.example.estateestimator.admin.dto.AdminUserResponse;
import com.example.estateestimator.admin.dto.HudImportResponse;
import com.example.estateestimator.admin.service.AdminPropertyService;
import com.example.estateestimator.admin.service.AdminUserService;
import com.example.estateestimator.admin.service.HudImportService;
import com.example.estateestimator.property.dto.PropertyResponse;
import com.example.estateestimator.security.AuthUser;

/** Административные операции. Доступ только роли admin. */
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final AdminUserService userService;
    private final AdminPropertyService propertyService;
    private final HudImportService hudImportService;

    public AdminController(AdminUserService userService,
                           AdminPropertyService propertyService,
                           HudImportService hudImportService) {
        this.userService = userService;
        this.propertyService = propertyService;
        this.hudImportService = hudImportService;
    }

    @GetMapping("/users")
    public List<AdminUserResponse> listUsers(@RequestParam(required = false) String q) {
        return userService.list(q);
    }

    @GetMapping("/properties")
    public List<AdminPropertyResponse> listProperties(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String status) {
        return propertyService.list(q, status);
    }

    @PostMapping("/users/{id}/block")
    public AdminUserResponse blockUser(@PathVariable UUID id,
                                       @AuthenticationPrincipal AuthUser admin) {
        return userService.block(id, admin);
    }

    @PostMapping("/users/{id}/unblock")
    public AdminUserResponse unblockUser(@PathVariable UUID id) {
        return userService.unblock(id);
    }

    @PostMapping("/properties/{id}/unpublish")
    public PropertyResponse unpublishProperty(@PathVariable UUID id,
                                              @AuthenticationPrincipal AuthUser admin) {
        return propertyService.unpublish(id, admin.id());
    }

    @PostMapping(value = "/hud/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.OK)
    public HudImportResponse importHud(@RequestPart("file") MultipartFile file) {
        return hudImportService.importCsv(file);
    }
}
