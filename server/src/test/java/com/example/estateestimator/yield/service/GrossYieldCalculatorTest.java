package com.example.estateestimator.yield.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

class GrossYieldCalculatorTest {

    private final GrossYieldCalculator calculator = new GrossYieldCalculator();

    @Test
    void calculatesGrossYieldByApprovedFormula() {
        assertThat(calculator.calculate(new BigDecimal("1250.00"), new BigDecimal("250000.00")))
                .isEqualByComparingTo("6.00");
        assertThat(calculator.calculate(new BigDecimal("1600.00"), new BigDecimal("400000.00")))
                .isEqualByComparingTo("4.80");
        assertThat(calculator.calculate(new BigDecimal("1000.00"), new BigDecimal("700000.00")))
                .isEqualByComparingTo("1.71");
    }

    @Test
    void calculatesAnnualRent() {
        assertThat(calculator.annualRent(new BigDecimal("1250.00")))
                .isEqualByComparingTo("15000.00");
    }

    @Test
    void rejectsMissingOrNonPositiveInputs() {
        assertThatThrownBy(() -> calculator.calculate(null, BigDecimal.TEN))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> calculator.calculate(BigDecimal.ZERO, BigDecimal.TEN))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> calculator.calculate(BigDecimal.TEN, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> calculator.calculate(BigDecimal.TEN, BigDecimal.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> calculator.annualRent(null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
