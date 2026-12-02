package com.example.estateestimator.property.entity;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter
public class PropertyStatusConverter implements AttributeConverter<PropertyStatus, String> {

    @Override
    public String convertToDatabaseColumn(PropertyStatus attribute) {
        return attribute == null ? null : attribute.value();
    }

    @Override
    public PropertyStatus convertToEntityAttribute(String dbData) {
        return dbData == null ? null : PropertyStatus.fromValue(dbData);
    }
}
