package com.example.estateestimator.admin.dto;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import com.example.estateestimator.user.entity.Role;
import com.example.estateestimator.user.entity.User;

public record AdminUserResponse(
        UUID id,
        String email,
        String firstName,
        String lastName,
        List<String> roles,
        boolean blocked,
        LocalDateTime createdAt
) {
    public static AdminUserResponse from(User user) {
        return new AdminUserResponse(
                user.getId(),
                user.getEmail(),
                user.getFirstName(),
                user.getLastName(),
                user.getRoles().stream().map(Role::getCode).sorted().toList(),
                user.isBlocked(),
                user.getCreatedAt());
    }
}
