package com.example.estateestimator.yield.controller;

import java.math.BigDecimal;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.estateestimator.rental.dto.RentalInput;
import com.example.estateestimator.yield.dto.GrossYieldResponse;
import com.example.estateestimator.yield.service.GrossYieldService;

/** Публичный расчёт доходности по переданной цене и характеристикам объекта. */
@RestController
@RequestMapping("/api/v1/analytics")
public class GrossYieldController {

    private final GrossYieldService grossYieldService;

    public GrossYieldController(GrossYieldService grossYieldService) {
        this.grossYieldService = grossYieldService;
    }

    @GetMapping("/gross-yield")
    public GrossYieldResponse grossYield(
            @RequestParam(required = false) BigDecimal price,
            @RequestParam(defaultValue = "USD") String priceCurrency,
            @RequestParam(required = false) String zipCode,
            @RequestParam(required = false) BigDecimal area,
            @RequestParam(required = false) Integer bedrooms,
            @RequestParam(defaultValue = "US") String countryCode) {
        RentalInput rentalInput = new RentalInput(
                null,
                zipCode,
                countryCode,
                "USD",
                area,
                bedrooms == null ? 0 : bedrooms);
        return grossYieldService.estimate(
                null, price, priceCurrency, "request_input", null, rentalInput);
    }
}
