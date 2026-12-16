package com.example.estateestimator.analytics.controller;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.estateestimator.analytics.dto.MarketHistoryResponse;
import com.example.estateestimator.analytics.service.MarketHistoryService;

/** Публичная историческая рыночная аналитика по территориям. */
@RestController
@RequestMapping("/api/v1/analytics")
public class MarketHistoryController {

    private final MarketHistoryService marketHistoryService;

    public MarketHistoryController(MarketHistoryService marketHistoryService) {
        this.marketHistoryService = marketHistoryService;
    }

    @GetMapping("/market-history")
    public MarketHistoryResponse marketHistory(
            @RequestParam(required = false) String territoryLevel,
            @RequestParam(required = false) String zipCode,
            @RequestParam(required = false) String regionCode,
            @RequestParam(required = false) String metricName,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return marketHistoryService.history(territoryLevel, zipCode, regionCode, metricName, from, to);
    }
}
