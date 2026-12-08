package com.example.estateestimator.rental.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import com.example.estateestimator.rental.exception.InvalidRentalInputException;

class RentalCalculatorTest {

    private final RentalCalculator calculator = new RentalCalculator();

    @Test
    void twoBedroomAtReferenceAreaReturnsHudBedroomRate() {
        RentalCalculator.Calculation result = calculator.calculate(
                new BigDecimal("1250.00"), new BigDecimal("1250.00"), new BigDecimal("75"), 2);

        assertThat(result.areaCoefficient()).isEqualByComparingTo("1.000000");
        assertThat(result.roomsCoefficient()).isEqualByComparingTo("1.000000");
        assertThat(result.referenceArea()).isEqualTo(75);
        assertThat(result.estimatedMonthlyRent()).isEqualByComparingTo("1250.00");
    }

    @Test
    void oneBedroomUsesHudRoomRatio() {
        RentalCalculator.Calculation result = calculator.calculate(
                new BigDecimal("1250.00"), new BigDecimal("1050.00"), new BigDecimal("50"), 1);

        assertThat(result.roomsCoefficient()).isEqualByComparingTo("0.840000");
        assertThat(result.referenceArea()).isEqualTo(50);
        assertThat(result.estimatedMonthlyRent()).isEqualByComparingTo("1050.00");
    }

    @Test
    void threeBedroomAtReferenceAreaReturnsHudBedroomRate() {
        RentalCalculator.Calculation result = calculator.calculate(
                new BigDecimal("1250.00"), new BigDecimal("1600.00"), new BigDecimal("95"), 3);

        assertThat(result.roomsCoefficient()).isEqualByComparingTo("1.280000");
        assertThat(result.estimatedMonthlyRent()).isEqualByComparingTo("1600.00");
    }

    @Test
    void fourBedroomUsesMethodologyReferenceArea() {
        RentalCalculator.Calculation result = calculator.calculate(
                new BigDecimal("1250.00"), new BigDecimal("1900.00"), new BigDecimal("115"), 4);

        assertThat(result.referenceArea()).isEqualTo(115);
        assertThat(result.estimatedMonthlyRent()).isEqualByComparingTo("1900.00");
    }

    @Test
    void areaCoefficientIsPowerFunction() {
        RentalCalculator.Calculation result = calculator.calculate(
                new BigDecimal("1250.00"), new BigDecimal("1250.00"), new BigDecimal("100"), 2);

        assertThat(result.areaCoefficient()).isEqualByComparingTo("1.223086");
        assertThat(result.estimatedMonthlyRent()).isEqualByComparingTo("1528.86");
    }

    @Test
    void combinesAreaAndRoomCoefficients() {
        RentalCalculator.Calculation result = calculator.calculate(
                new BigDecimal("1250.00"), new BigDecimal("1050.00"), new BigDecimal("60"), 1);

        assertThat(result.areaCoefficient()).isEqualByComparingTo("1.136127");
        assertThat(result.estimatedMonthlyRent()).isEqualByComparingTo("1192.93");
    }

    @Test
    void rejectsInvalidRatesAreaAndBedrooms() {
        assertThatThrownBy(() -> calculator.calculate(BigDecimal.ZERO, new BigDecimal("1000"),
                new BigDecimal("75"), 2)).isInstanceOf(InvalidRentalInputException.class);

        assertThatThrownBy(() -> calculator.calculate(new BigDecimal("1000"), null,
                new BigDecimal("75"), 2)).isInstanceOf(InvalidRentalInputException.class);

        assertThatThrownBy(() -> calculator.calculate(new BigDecimal("1000"), new BigDecimal("1000"),
                BigDecimal.ZERO, 2)).isInstanceOf(InvalidRentalInputException.class);

        assertThatThrownBy(() -> calculator.calculate(new BigDecimal("1000"), new BigDecimal("1000"),
                new BigDecimal("75"), 0)).isInstanceOf(InvalidRentalInputException.class);

        assertThatThrownBy(() -> calculator.calculate(new BigDecimal("1000"), new BigDecimal("1000"),
                new BigDecimal("75"), 5)).isInstanceOf(InvalidRentalInputException.class);
    }
}
