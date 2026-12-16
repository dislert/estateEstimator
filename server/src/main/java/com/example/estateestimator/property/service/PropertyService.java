package com.example.estateestimator.property.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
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
import com.example.estateestimator.rental.dto.RentalEstimateResponse;
import com.example.estateestimator.rental.dto.RentalInput;
import com.example.estateestimator.rental.service.RentalEstimateService;
import com.example.estateestimator.security.AuthUser;
import com.example.estateestimator.yield.dto.GrossYieldResponse;
import com.example.estateestimator.yield.service.GrossYieldService;

@Service
public class PropertyService {

    private final PropertyRepository properties;
    private final PropertyLocationRepository locations;
    private final PropertyPhotoRepository photos;
    private final RentalEstimateService rentalEstimateService;
    private final GrossYieldService grossYieldService;

    public PropertyService(PropertyRepository properties, PropertyLocationRepository locations,
                           PropertyPhotoRepository photos, RentalEstimateService rentalEstimateService,
                           GrossYieldService grossYieldService) {
        this.properties = properties;
        this.locations = locations;
        this.photos = photos;
        this.rentalEstimateService = rentalEstimateService;
        this.grossYieldService = grossYieldService;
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

        PropertyLocation location = newLocation(property.getId(), request.location());
        locations.save(location);
        return PropertyResponse.from(property, location, List.of());
    }

    @Transactional(readOnly = true)
    public List<PropertySummaryResponse> listOwned(UUID ownerId) {
        return properties.findByOwnerIdOrderByUpdatedAtDesc(ownerId).stream()
                .map(property -> PropertySummaryResponse.from(property,
                        photos.findByPropertyIdOrderBySortOrderAscCreatedAtAsc(property.getId()).stream()
                                .findFirst()
                                .map(PropertyPhoto::getFileUrl)
                                .orElse(null)))
                .toList();
    }

    @Transactional(readOnly = true)
    public PropertyResponse get(UUID propertyId, AuthUser principal) {
        Property property = requireAccessible(propertyId, principal);
        return toResponse(property);
    }

    /** Публичная карточка: доступна только для опубликованного объявления. */
    @Transactional(readOnly = true)
    public PropertyResponse getPublished(UUID propertyId) {
        Property property = properties.findById(propertyId)
                .orElseThrow(PropertyNotFoundException::new);
        if (property.getStatus() != PropertyStatus.PUBLISHED) {
            throw new PropertyNotFoundException();
        }
        return toResponse(property);
    }

    /** Расчёт аренды по характеристикам объявления; формула находится в rental-модуле. */
    @Transactional(readOnly = true)
    public RentalEstimateResponse estimateRent(UUID propertyId, AuthUser principal) {
        Property property = requireAccessible(propertyId, principal);
        PropertyLocation location = locations.findById(propertyId)
                .orElseThrow(() -> new IllegalStateException("У объявления отсутствует локация"));

        return rentalEstimateService.estimate(new RentalInput(
                property.getId(),
                location.getZipCode(),
                location.getCountry(),
                property.getCurrency(),
                property.getArea(),
                property.getBedrooms()));
    }

    /** Оценка валовой годовой доходности по текущей цене и HUD-аренде. */
    @Transactional(readOnly = true)
    public GrossYieldResponse estimateGrossYield(UUID propertyId, AuthUser principal) {
        Property property = requireAccessible(propertyId, principal);
        PropertyLocation location = locations.findById(propertyId)
                .orElseThrow(() -> new IllegalStateException("У объявления отсутствует локация"));

        RentalInput rentalInput = new RentalInput(
                property.getId(),
                location.getZipCode(),
                location.getCountry(),
                property.getCurrency(),
                property.getArea(),
                property.getBedrooms());

        return grossYieldService.estimate(
                property.getId(),
                property.getPrice(),
                property.getCurrency(),
                "property_listing",
                property.getUpdatedAt(),
                rentalInput);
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
                .orElseGet(() -> newLocation(propertyId, request.location()));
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

    /** Проверяет существование объявления и права владельца. */
    public Property requireAccessible(UUID propertyId, AuthUser principal) {
        Property property = properties.findById(propertyId)
                .orElseThrow(PropertyNotFoundException::new);
        if (!property.getOwnerId().equals(principal.id())) {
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
        boolean manuallyEntered = Boolean.TRUE.equals(request.manuallyEntered());
        String source = resolveGeocodingSource(request, manuallyEntered);
        LocalDateTime geocodedAt = "photon".equals(source)
                ? (location.getGeocodedAt() == null ? LocalDateTime.now() : location.getGeocodedAt())
                : null;

        location.update(
                request.zipCode().trim(),
                request.country(),
                trimToNull(request.region()),
                request.city().trim(),
                trimToNull(request.street()),
                trimToNull(request.houseNumber()),
                request.latitude(),
                request.longitude(),
                manuallyEntered,
                resolveNormalizedAddress(request),
                trimToNull(request.district()),
                source,
                geocodedAt);
    }

    private static PropertyLocation newLocation(UUID propertyId, LocationRequest request) {
        boolean manuallyEntered = Boolean.TRUE.equals(request.manuallyEntered());
        String source = resolveGeocodingSource(request, manuallyEntered);
        LocalDateTime geocodedAt = "photon".equals(source) ? LocalDateTime.now() : null;

        return new PropertyLocation(
                propertyId,
                request.zipCode().trim(),
                request.country(),
                trimToNull(request.region()),
                request.city().trim(),
                trimToNull(request.street()),
                trimToNull(request.houseNumber()),
                request.latitude(),
                request.longitude(),
                manuallyEntered,
                resolveNormalizedAddress(request),
                trimToNull(request.district()),
                source,
                geocodedAt);
    }

    private static String resolveGeocodingSource(LocationRequest request, boolean manuallyEntered) {
        if (request.geocodingSource() != null && !request.geocodingSource().isBlank()) {
            return request.geocodingSource().trim().toLowerCase(Locale.ROOT);
        }
        // Если обработчик выбрал подсказку Photon, клиент передаёт normalizedAddress.
        boolean hasPhotonResult = !manuallyEntered && trimToNull(request.normalizedAddress()) != null;
        return hasPhotonResult ? "photon" : "manual";
    }

    private static String resolveNormalizedAddress(LocationRequest request) {
        String normalized = trimToNull(request.normalizedAddress());
        if (normalized != null) {
            return normalized;
        }

        String streetLine = joinNonBlank(" ", trimToNull(request.street()), trimToNull(request.houseNumber()));
        String regionLine = joinNonBlank(" ", trimToNull(request.region()), trimToNull(request.zipCode()));
        return joinNonBlank(", ", streetLine, trimToNull(request.city()), regionLine, request.country());
    }

    private static String joinNonBlank(String separator, String... parts) {
        List<String> values = new ArrayList<>();
        for (String part : parts) {
            if (part != null && !part.isBlank()) {
                values.add(part.trim());
            }
        }
        return values.isEmpty() ? null : String.join(separator, values);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
