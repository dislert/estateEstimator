package com.example.estateestimator.application.service;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.estateestimator.application.dto.ApplicationCreateRequest;
import com.example.estateestimator.application.dto.ApplicationResponse;
import com.example.estateestimator.application.dto.ApplicationStatusResponse;
import com.example.estateestimator.application.dto.ApplicationStatusUpdateRequest;
import com.example.estateestimator.application.entity.ApplicationStatus;
import com.example.estateestimator.application.entity.PropertyApplication;
import com.example.estateestimator.application.exception.ActiveApplicationExistsException;
import com.example.estateestimator.application.exception.ApplicationAccessDeniedException;
import com.example.estateestimator.application.exception.ApplicationNotFoundException;
import com.example.estateestimator.application.exception.InvalidApplicationException;
import com.example.estateestimator.application.exception.InvalidApplicationStatusException;
import com.example.estateestimator.application.repository.PropertyApplicationRepository;
import com.example.estateestimator.chat.entity.Chat;
import com.example.estateestimator.chat.repository.ChatRepository;
import com.example.estateestimator.property.entity.Property;
import com.example.estateestimator.property.entity.PropertyStatus;
import com.example.estateestimator.property.exception.PropertyNotFoundException;
import com.example.estateestimator.property.repository.PropertyRepository;
import com.example.estateestimator.security.AuthUser;

@Service
public class PropertyApplicationService {

    private static final Collection<ApplicationStatus> ACTIVE_STATUSES =
            List.of(ApplicationStatus.NEW, ApplicationStatus.IN_PROGRESS);

    private final PropertyApplicationRepository applications;
    private final PropertyRepository properties;
    private final ChatRepository chats;

    public PropertyApplicationService(PropertyApplicationRepository applications,
                                      PropertyRepository properties,
                                      ChatRepository chats) {
        this.applications = applications;
        this.properties = properties;
        this.chats = chats;
    }

    @Transactional
    public ApplicationResponse create(UUID buyerId, ApplicationCreateRequest request) {
        Property property = properties.findById(request.propertyId())
                .orElseThrow(PropertyNotFoundException::new);
        if (property.getStatus() != PropertyStatus.PUBLISHED) {
            throw new InvalidApplicationException("Applications are available only for published properties");
        }
        if (property.getOwnerId().equals(buyerId)) {
            throw new InvalidApplicationException("You cannot create an application for your own property");
        }

        applications.findActive(property.getId(), buyerId, ACTIVE_STATUSES)
                .ifPresent(existing -> {
                    throw new ActiveApplicationExistsException(existing.getId());
                });

        Chat chat = chats.findByPropertyIdAndBuyerIdAndOwnerId(
                        property.getId(), buyerId, property.getOwnerId())
                .orElseGet(() -> chats.saveAndFlush(new Chat(property.getId(), buyerId, property.getOwnerId())));

        PropertyApplication application = new PropertyApplication(
                property.getId(),
                buyerId,
                property.getOwnerId(),
                chat.getId(),
                request.message().trim());
        try {
            applications.saveAndFlush(application);
        } catch (DataIntegrityViolationException e) {
            // Гонку двух одновременных заявок ловит частичный уникальный индекс uq_applications_active.
            PropertyApplication existing = applications
                    .findActive(property.getId(), buyerId, ACTIVE_STATUSES)
                    .orElseThrow(() -> e);
            throw new ActiveApplicationExistsException(existing.getId());
        }
        return ApplicationResponse.from(application, property);
    }

    @Transactional(readOnly = true)
    public List<ApplicationResponse> list(UUID userId, String role) {
        List<PropertyApplication> found;
        if (role == null || role.isBlank()) {
            found = applications.findAllForUser(userId);
        } else {
            String normalized = role.trim().toLowerCase(java.util.Locale.ROOT);
            found = switch (normalized) {
                case "buyer" -> applications.findByBuyerIdOrderByUpdatedAtDesc(userId);
                case "owner" -> applications.findByOwnerIdOrderByUpdatedAtDesc(userId);
                default -> throw new InvalidApplicationException("role must be buyer or owner");
            };
        }

        Set<UUID> propertyIds = found.stream()
                .map(PropertyApplication::getPropertyId)
                .collect(Collectors.toSet());
        Map<UUID, Property> byId = properties.findAllById(propertyIds).stream()
                .collect(Collectors.toMap(Property::getId, Function.identity()));

        return found.stream()
                .map(application -> ApplicationResponse.from(application,
                        propertyOrThrow(byId, application.getPropertyId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public ApplicationResponse get(UUID applicationId, AuthUser principal) {
        PropertyApplication application = requireParticipant(applicationId, principal.id());
        return toResponse(application);
    }

    @Transactional(readOnly = true)
    public ApplicationStatusResponse status(UUID applicationId, AuthUser principal) {
        PropertyApplication application = requireParticipant(applicationId, principal.id());
        return new ApplicationStatusResponse(
                application.getId(), application.getStatus(), application.getUpdatedAt());
    }

    @Transactional
    public ApplicationResponse updateStatus(UUID applicationId, AuthUser principal,
                                            ApplicationStatusUpdateRequest request) {
        PropertyApplication application = find(applicationId);
        if (!application.getOwnerId().equals(principal.id())) {
            throw new ApplicationAccessDeniedException();
        }

        ApplicationStatus target = parseStatus(request.status());
        if (target == ApplicationStatus.CANCELLED) {
            throw new InvalidApplicationStatusException("Owner cannot cancel an application");
        }
        ApplicationStatus current = application.getStatus();
        if (current == target) {
            return toResponse(application);
        }
        if (!ownerCanMove(current, target)) {
            throw new InvalidApplicationStatusException(
                    "Cannot change status from " + current.value() + " to " + target.value());
        }

        application.changeStatus(target);
        applications.saveAndFlush(application);
        return toResponse(application);
    }

    @Transactional
    public ApplicationResponse cancel(UUID applicationId, AuthUser principal) {
        PropertyApplication application = find(applicationId);
        if (!application.getBuyerId().equals(principal.id())) {
            throw new ApplicationAccessDeniedException();
        }
        ApplicationStatus current = application.getStatus();
        if (current != ApplicationStatus.NEW && current != ApplicationStatus.IN_PROGRESS) {
            throw new InvalidApplicationStatusException(
                    "Only new or in-progress application can be cancelled");
        }
        application.changeStatus(ApplicationStatus.CANCELLED);
        applications.saveAndFlush(application);
        return toResponse(application);
    }

    public PropertyApplication requireParticipant(UUID applicationId, UUID userId) {
        PropertyApplication application = find(applicationId);
        if (!application.getBuyerId().equals(userId) && !application.getOwnerId().equals(userId)) {
            throw new ApplicationAccessDeniedException();
        }
        return application;
    }

    private PropertyApplication find(UUID applicationId) {
        return applications.findById(applicationId)
                .orElseThrow(ApplicationNotFoundException::new);
    }

    private ApplicationResponse toResponse(PropertyApplication application) {
        Property property = properties.findById(application.getPropertyId())
                .orElseThrow(PropertyNotFoundException::new);
        return ApplicationResponse.from(application, property);
    }

    private static Property propertyOrThrow(Map<UUID, Property> byId, UUID propertyId) {
        Property property = byId.get(propertyId);
        if (property == null) {
            throw new PropertyNotFoundException();
        }
        return property;
    }

    private static ApplicationStatus parseStatus(String value) {
        try {
            return ApplicationStatus.fromValue(value);
        } catch (IllegalArgumentException e) {
            throw new InvalidApplicationException(
                    "Unknown status. Allowed: new, in_progress, closed, rejected, cancelled");
        }
    }

    private static boolean ownerCanMove(ApplicationStatus current, ApplicationStatus target) {
        return switch (current) {
            case NEW -> target == ApplicationStatus.IN_PROGRESS
                    || target == ApplicationStatus.CLOSED
                    || target == ApplicationStatus.REJECTED;
            case IN_PROGRESS -> target == ApplicationStatus.CLOSED
                    || target == ApplicationStatus.REJECTED;
            default -> false;
        };
    }
}
