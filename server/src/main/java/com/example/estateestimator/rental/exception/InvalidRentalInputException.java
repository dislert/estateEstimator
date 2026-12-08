package com.example.estateestimator.rental.exception;

/** Некорректные характеристики для расчёта аренды (HTTP 400). */
public class InvalidRentalInputException extends RuntimeException {
    public InvalidRentalInputException(String message) {
        super(message);
    }
}
