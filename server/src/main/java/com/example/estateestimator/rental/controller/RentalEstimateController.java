package com.example.estateestimator.rental.controller;

import java.math.BigDecimal;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.estateestimator.rental.dto.RentalEstimateResponse;
import com.example.estateestimator.rental.dto.RentalInput;
import com.example.estateestimator.rental.service.RentalEstimateService;

/** Публичный расчёт по характеристикам, например для карточки объекта в каталоге. */
@RestController
@RequestMapping("/api/v1/analytics")
public class RentalEstimateController {

    private final RentalEstimateService rentalEstimateService;

    public RentalEstimateController(RentalEstimateService rentalEstimateService) {
        this.rentalEstimateService = rentalEstimateService;
    }

    @GetMapping("/rent-estimate")
    public RentalEstimateResponse estimate(
            @RequestParam String zipCode,
            @RequestParam BigDecimal area,
            @RequestParam int bedrooms,
            @RequestParam(defaultValue = "US") String countryCode,
            @RequestParam(defaultValue = "USD") String currency) {
        return rentalEstimateService.estimate(
                new RentalInput(null, zipCode, countryCode, currency, area, bedrooms));
    }
}
