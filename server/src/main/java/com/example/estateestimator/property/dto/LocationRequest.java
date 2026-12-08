package com.example.estateestimator.property.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Адрес и координаты объявления. */
public record LocationRequest(
        @NotBlank(message = "Zip-код обязателен")
        @Size(max = 20, message = "Zip-код не должен превышать 20 символов")
        String zipCode,

        @NotBlank(message = "Страна обязательна")
        @Pattern(regexp = "US|GB|FR", message = "Страна: US, GB или FR")
        String country,

        @Size(max = 100, message = "Регион не должен превышать 100 символов")
        String region,

        @NotBlank(message = "Город обязателен")
        @Size(max = 100, message = "Город не должен превышать 100 символов")
        String city,

        @Size(max = 255, message = "Улица не должна превышать 255 символов")
        String street,

        @Size(max = 20, message = "Номер дома не должен превышать 20 символов")
        String houseNumber,

        @NotNull(message = "Широта обязательна")
        @DecimalMin(value = "-90.0", message = "Широта должна быть не меньше -90")
        @DecimalMax(value = "90.0", message = "Широта должна быть не больше 90")
        @Digits(integer = 2, fraction = 8, message = "Широта: не более 2 цифр до и 8 после запятой")
        BigDecimal latitude,

        @NotNull(message = "Долгота обязательна")
        @DecimalMin(value = "-180.0", message = "Долгота должна быть не меньше -180")
        @DecimalMax(value = "180.0", message = "Долгота должна быть не больше 180")
        @Digits(integer = 3, fraction = 8, message = "Долгота: не более 3 цифр до и 8 после запятой")
        BigDecimal longitude,

        Boolean manuallyEntered,

        @Size(max = 1000, message = "Нормализованный адрес не должен превышать 1000 символов")
        String normalizedAddress,

        @Size(max = 100, message = "Район не должен превышать 100 символов")
        String district,

        @Pattern(regexp = "photon|manual", message = "Источник геокодирования: photon или manual")
        String geocodingSource
) {}
