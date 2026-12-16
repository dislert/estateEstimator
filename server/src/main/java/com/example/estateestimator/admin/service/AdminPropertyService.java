package com.example.estateestimator.admin.service;

import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.estateestimator.property.dto.PropertyResponse;
import com.example.estateestimator.property.entity.Property;
import com.example.estateestimator.property.entity.PropertyLocation;
import com.example.estateestimator.property.entity.PropertyPhoto;
import com.example.estateestimator.property.entity.PropertyStatus;
import com.example.estateestimator.property.exception.PropertyNotFoundException;
import com.example.estateestimator.property.repository.PropertyLocationRepository;
import com.example.estateestimator.property.repository.PropertyPhotoRepository;
import com.example.estateestimator.property.repository.PropertyRepository;

@Service
public class AdminPropertyService {

    private static final Logger log = LoggerFactory.getLogger(AdminPropertyService.class);

    private final PropertyRepository properties;
    private final PropertyLocationRepository locations;
    private final PropertyPhotoRepository photos;

    public AdminPropertyService(PropertyRepository properties, PropertyLocationRepository locations,
                                PropertyPhotoRepository photos) {
        this.properties = properties;
        this.locations = locations;
        this.photos = photos;
    }

    @Transactional
    public PropertyResponse unpublish(UUID propertyId, UUID adminId) {
        Property property = properties.findById(propertyId)
                .orElseThrow(PropertyNotFoundException::new);
        if (property.getStatus() != PropertyStatus.ARCHIVED) {
            property.changeStatus(PropertyStatus.ARCHIVED);
            properties.saveAndFlush(property);
        }
        PropertyLocation location = locations.findById(propertyId)
                .orElseThrow(() -> new IllegalStateException("Property location is missing"));
        List<PropertyPhoto> propertyPhotos =
                photos.findByPropertyIdOrderBySortOrderAscCreatedAtAsc(propertyId);
        log.info("Admin {} unpublished property {}", adminId, propertyId);
        return PropertyResponse.from(property, location, propertyPhotos);
    }
}
