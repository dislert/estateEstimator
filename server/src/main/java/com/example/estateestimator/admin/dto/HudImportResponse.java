package com.example.estateestimator.admin.dto;

import java.time.LocalDateTime;
import java.util.List;

public record HudImportResponse(
        int processed,
        int inserted,
        int updated,
        String sourceCode,
        List<Integer> fiscalYears,
        LocalDateTime loadedAt
) {}
