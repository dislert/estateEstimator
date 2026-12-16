package com.example.estateestimator.security;

import java.security.Principal;
import java.util.List;
import java.util.UUID;

/** Principal аутентифицированного пользователя (из JWT). */
public record AuthUser(UUID id, String email, List<String> roles) implements Principal {

    /** Имя Principal для STOMP user-destinations: стабильный id пользователя. */
    @Override
    public String getName() {
        return id.toString();
    }
}
