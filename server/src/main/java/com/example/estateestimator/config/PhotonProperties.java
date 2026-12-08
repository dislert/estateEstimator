package com.example.estateestimator.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Настройки прокси к Photon (геокодирование). */
@ConfigurationProperties(prefix = "app.photon")
public record PhotonProperties(
        String baseUrl,
        String userAgent,
        int connectTimeoutMs,
        int readTimeoutMs
) {}
