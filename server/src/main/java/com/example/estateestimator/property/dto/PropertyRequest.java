package com.example.estateestimator.property.dto;

import java.math.BigDecimal;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Полное состояние объявления для создания и автосохранения.
 * PUT-обновление идемпотентно: повторные сохранения меняют ту же запись и не создают дубликаты.
 */
public record PropertyRequest(
        @NotBlank(message = "Заголовок обязателен")
        @Size(max = 255, message = "Заголовок не должен превышать 255 символов")
        String title,

        @Size(max = 10000, message = "Описание не должно превышать 10000 символов")
        String description,

        @NotNull(message = "Цена обязательна")
        @DecimalMin(value = "0.01", message = "Цена должна быть больше 0")
        @Digits(integer = 13, fraction = 2, message = "Цена: не более 13 цифр до и 2 после запятой")
        BigDecimal price,

        @NotBlank(message = "Валюта обязательна")
        @Pattern(regexp = "USD|EUR|GBP", message = "Валюта: USD, EUR или GBP")
        String currency,

        @NotBlank(message = "Тип недвижимости обязателен")
        @Pattern(regexp = "apartment|house", message = "Тип недвижимости: apartment или house")
        String propertyType,

        @NotNull(message = "Площадь обязательна")
        @DecimalMin(value = "0.01", message = "Площадь должна быть больше 0")
        @Digits(integer = 6, fraction = 2, message = "Площадь: не более 6 цифр до и 2 после запятой")
        BigDecimal area,

        @NotNull(message = "Количество комнат обязательно")
        @Min(value = 1, message = "Количество комнат должно быть не меньше 1")
        Integer rooms,

        @NotNull(message = "Количество спален обязательно")
        @Min(value = 1, message = "Количество спален должно быть не меньше 1")
        @Max(value = 4, message = "Количество спален должно быть не больше 4")
        Integer bedrooms,

        @NotNull(message = "Локация обязательна")
        @Valid
        LocationRequest location
) {}
