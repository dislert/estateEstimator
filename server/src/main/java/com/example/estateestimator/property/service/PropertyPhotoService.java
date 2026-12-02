package com.example.estateestimator.property.service;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.example.estateestimator.property.dto.PhotoResponse;
import com.example.estateestimator.property.entity.PropertyPhoto;
import com.example.estateestimator.property.exception.PhotoNotFoundException;
import com.example.estateestimator.property.repository.PropertyPhotoRepository;
import com.example.estateestimator.security.AuthUser;
import com.example.estateestimator.storage.PhotoStorageService;
import com.example.estateestimator.storage.PhotoStorageService.StoredPhoto;

@Service
public class PropertyPhotoService {

    private final PropertyService propertyService;
    private final PropertyPhotoRepository photos;
    private final PhotoStorageService storage;

    public PropertyPhotoService(PropertyService propertyService, PropertyPhotoRepository photos,
                                PhotoStorageService storage) {
        this.propertyService = propertyService;
        this.photos = photos;
        this.storage = storage;
    }

    public PhotoResponse upload(UUID propertyId, MultipartFile file, AuthUser principal) {
        propertyService.requireAccessible(propertyId, principal);

        StoredPhoto stored = storage.upload(propertyId, file);
        try {
            int sortOrder = photos.findTopByPropertyIdOrderBySortOrderDesc(propertyId)
                    .map(photo -> photo.getSortOrder() + 1)
                    .orElse(0);
            PropertyPhoto photo = new PropertyPhoto(propertyId, stored.url(), sortOrder);
            photos.saveAndFlush(photo);
            return PhotoResponse.from(photo);
        } catch (RuntimeException e) {
            // Не оставляем файл-сироту в MinIO, если запись в БД не сохранилась.
            storage.delete(stored.objectKey());
            throw e;
        }
    }

    public void delete(UUID propertyId, UUID photoId, AuthUser principal) {
        propertyService.requireAccessible(propertyId, principal);
        PropertyPhoto photo = photos.findByIdAndPropertyId(photoId, propertyId)
                .orElseThrow(PhotoNotFoundException::new);
        storage.deleteByUrl(photo.getFileUrl());
        photos.delete(photo);
    }
}
