package com.example.estateestimator.rental.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import com.example.estateestimator.rental.exception.InvalidRentalInputException;

class RentalCalculatorTest {

    private final RentalCalculator calculator = new RentalCalculator();

    @Test
    void twoBedroomAtReferenceAreaReturnsHudBaseRate() {
        RentalCalculator.Calculation result = calculator.calculate(
                new BigDecimal("1250.00"), new BigDecimal("75"), 2);

        assertThat(result.areaCoefficient()).isEqualByComparingTo("1.000000");
        assertThat(result.roomsCoefficient()).isEqualByComparingTo("1.000000");
        assertThat(result.referenceArea()).isEqualTo(75);
        assertThat(result.estimatedMonthlyRent()).isEqualByComparingTo("1250.00");
    }

    @Test
    void anyBedroomCountUsesRoomsCoefficientOne() {
        RentalCalculator.Calculation oneBr = calculator.calculate(
                new BigDecimal("1250.00"), new BigDecimal("50"), 1);
        RentalCalculator.Calculation threeBr = calculator.calculate(
                new BigDecimal("1250.00"), new BigDecimal("95"), 3);
        RentalCalculator.Calculation fourBr = calculator.calculate(
                new BigDecimal("1250.00"), new BigDecimal("115"), 4);

        assertThat(oneBr.roomsCoefficient()).isEqualByComparingTo("1.000000");
        assertThat(oneBr.estimatedMonthlyRent()).isEqualByComparingTo("1250.00");
        assertThat(threeBr.roomsCoefficient()).isEqualByComparingTo("1.000000");
        assertThat(threeBr.estimatedMonthlyRent()).isEqualByComparingTo("1250.00");
        assertThat(fourBr.referenceArea()).isEqualTo(115);
        assertThat(fourBr.roomsCoefficient()).isEqualByComparingTo("1.000000");
        assertThat(fourBr.estimatedMonthlyRent()).isEqualByComparingTo("1250.00");
    }

    @Test
    void areaCoefficientIsPowerFunction() {
        RentalCalculator.Calculation result = calculator.calculate(
                new BigDecimal("1250.00"), new BigDecimal("100"), 2);

        assertThat(result.areaCoefficient()).isEqualByComparingTo("1.223086");
        assertThat(result.estimatedMonthlyRent()).isEqualByComparingTo("1528.86");
    }

    @Test
    void smallOneBedroomUsesItsReferenceArea() {
        RentalCalculator.Calculation result = calculator.calculate(
                new BigDecimal("1250.00"), new BigDecimal("60"), 1);

        assertThat(result.areaCoefficient()).isEqualByComparingTo("1.136127");
        assertThat(result.roomsCoefficient()).isEqualByComparingTo("1.000000");
        assertThat(result.estimatedMonthlyRent()).isEqualByComparingTo("1420.16");
    }

    @Test
    void rejectsInvalidRateAreaAndBedrooms() {
        assertThatThrownBy(() -> calculator.calculate(BigDecimal.ZERO, new BigDecimal("75"), 2))
                .isInstanceOf(InvalidRentalInputException.class);

        assertThatThrownBy(() -> calculator.calculate(null, new BigDecimal("75"), 2))
                .isInstanceOf(InvalidRentalInputException.class);

        assertThatThrownBy(() -> calculator.calculate(new BigDecimal("1000"), BigDecimal.ZERO, 2))
                .isInstanceOf(InvalidRentalInputException.class);

        assertThatThrownBy(() -> calculator.calculate(new BigDecimal("1000"), new BigDecimal("75"), 0))
                .isInstanceOf(InvalidRentalInputException.class);

        assertThatThrownBy(() -> calculator.calculate(new BigDecimal("1000"), new BigDecimal("75"), 5))
                .isInstanceOf(InvalidRentalInputException.class);
    }
}
