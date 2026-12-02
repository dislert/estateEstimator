package com.example.estateestimator.property.service;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.estateestimator.property.dto.LocationRequest;
import com.example.estateestimator.property.dto.PropertyRequest;
import com.example.estateestimator.property.dto.PropertyResponse;
import com.example.estateestimator.property.dto.PropertySummaryResponse;
import com.example.estateestimator.property.entity.Property;
import com.example.estateestimator.property.entity.PropertyLocation;
import com.example.estateestimator.property.entity.PropertyPhoto;
import com.example.estateestimator.property.entity.PropertyStatus;
import com.example.estateestimator.property.exception.InvalidPropertyStatusException;
import com.example.estateestimator.property.exception.PropertyAccessDeniedException;
import com.example.estateestimator.property.exception.PropertyNotFoundException;
import com.example.estateestimator.property.repository.PropertyLocationRepository;
import com.example.estateestimator.property.repository.PropertyPhotoRepository;
import com.example.estateestimator.property.repository.PropertyRepository;
import com.example.estateestimator.security.AuthUser;

@Service
public class PropertyService {

    private final PropertyRepository properties;
    private final PropertyLocationRepository locations;
    private final PropertyPhotoRepository photos;

    public PropertyService(PropertyRepository properties, PropertyLocationRepository locations,
                           PropertyPhotoRepository photos) {
        this.properties = properties;
        this.locations = locations;
        this.photos = photos;
    }

    @Transactional
    public PropertyResponse create(UUID ownerId, PropertyRequest request) {
        Property property = new Property(
                ownerId,
                request.title().trim(),
                trimToNull(request.description()),
                request.price(),
                request.currency(),
                request.propertyType(),
                request.area(),
                request.rooms(),
                request.bedrooms());
        properties.saveAndFlush(property);

        PropertyLocation location = new PropertyLocation(
                property.getId(),
                request.location().zipCode().trim(),
                request.location().country(),
                trimToNull(request.location().region()),
                request.location().city().trim(),
                trimToNull(request.location().street()),
                trimToNull(request.location().houseNumber()),
                request.location().latitude(),
                request.location().longitude(),
                Boolean.TRUE.equals(request.location().manuallyEntered()));
        locations.save(location);

        return PropertyResponse.from(property, location, List.of());
    }

    @Transactional(readOnly = true)
    public List<PropertySummaryResponse> listOwned(UUID ownerId) {
        return properties.findByOwnerIdOrderByUpdatedAtDesc(ownerId).stream()
                .map(PropertySummaryResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public PropertyResponse get(UUID propertyId, AuthUser principal) {
        Property property = requireAccessible(propertyId, principal);
        return toResponse(property);
    }

    /**
     * Полное обновление объявления. Используется и для автосохранения:
     * повторный PUT с тем же id обновляет существующую запись, а не создаёт новую.
     */
    @Transactional
    public PropertyResponse update(UUID propertyId, AuthUser principal, PropertyRequest request) {
        Property property = requireAccessible(propertyId, principal);
        property.update(
                request.title().trim(),
                trimToNull(request.description()),
                request.price(),
                request.currency(),
                request.propertyType(),
                request.area(),
                request.rooms(),
                request.bedrooms());
        properties.saveAndFlush(property);

        PropertyLocation location = locations.findById(propertyId)
                .orElseGet(() -> new PropertyLocation(
                        propertyId,
                        request.location().zipCode().trim(),
                        request.location().country(),
                        trimToNull(request.location().region()),
                        request.location().city().trim(),
                        trimToNull(request.location().street()),
                        trimToNull(request.location().houseNumber()),
                        request.location().latitude(),
                        request.location().longitude(),
                        Boolean.TRUE.equals(request.location().manuallyEntered())));
        applyLocation(location, request.location());
        locations.save(location);

        return toResponse(property);
    }

    @Transactional
    public PropertyResponse publish(UUID propertyId, AuthUser principal) {
        Property property = requireAccessible(propertyId, principal);
        if (property.getStatus() != PropertyStatus.PUBLISHED) {
            property.changeStatus(PropertyStatus.PUBLISHED);
            properties.saveAndFlush(property);
        }
        return toResponse(property);
    }

    @Transactional
    public PropertyResponse unpublish(UUID propertyId, AuthUser principal) {
        Property property = requireAccessible(propertyId, principal);
        if (property.getStatus() == PropertyStatus.DRAFT) {
            throw new InvalidPropertyStatusException("Черновик нельзя снять с публикации");
        }
        if (property.getStatus() != PropertyStatus.ARCHIVED) {
            property.changeStatus(PropertyStatus.ARCHIVED);
            properties.saveAndFlush(property);
        }
        return toResponse(property);
    }

    /** Проверяет существование объявления и права текущего пользователя. */
    public Property requireAccessible(UUID propertyId, AuthUser principal) {
        Property property = properties.findById(propertyId)
                .orElseThrow(PropertyNotFoundException::new);
        boolean admin = principal.roles() != null
                && principal.roles().stream().anyMatch("admin"::equalsIgnoreCase);
        if (!admin && !property.getOwnerId().equals(principal.id())) {
            throw new PropertyAccessDeniedException();
        }
        return property;
    }

    private PropertyResponse toResponse(Property property) {
        PropertyLocation location = locations.findById(property.getId())
                .orElseThrow(() -> new IllegalStateException("У объявления отсутствует локация"));
        List<PropertyPhoto> propertyPhotos =
                photos.findByPropertyIdOrderBySortOrderAscCreatedAtAsc(property.getId());
        return PropertyResponse.from(property, location, propertyPhotos);
    }

    private static void applyLocation(PropertyLocation location, LocationRequest request) {
        location.update(
                request.zipCode().trim(),
                request.country(),
                trimToNull(request.region()),
                request.city().trim(),
                trimToNull(request.street()),
                trimToNull(request.houseNumber()),
                request.latitude(),
                request.longitude(),
                Boolean.TRUE.equals(request.manuallyEntered()));
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
