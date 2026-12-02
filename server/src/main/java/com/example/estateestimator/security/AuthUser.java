package com.example.estateestimator.security;

import java.util.List;
import java.util.UUID;

/** Principal аутентифицированного пользователя (из JWT). */
public record AuthUser(UUID id, String email, List<String> roles) {}
