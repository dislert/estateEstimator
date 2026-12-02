package com.example.estateestimator.storage;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.example.estateestimator.config.S3Properties;

import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

/** Загрузка фотографий объявлений в MinIO/S3. */
@Service
public class PhotoStorageService {

    private static final long MAX_PHOTO_SIZE_BYTES = 10L * 1024 * 1024;
    private static final Map<String, String> ALLOWED_TYPES = Map.of(
            "image/jpeg", "jpg",
            "image/png", "png",
            "image/webp", "webp");

    private final S3Client s3;
    private final S3Properties props;

    public PhotoStorageService(S3Client s3, S3Properties props) {
        this.s3 = s3;
        this.props = props;
    }

    public StoredPhoto upload(UUID propertyId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidPhotoException("Файл фотографии не передан");
        }
        if (file.getSize() > MAX_PHOTO_SIZE_BYTES) {
            throw new InvalidPhotoException("Фотография не должна превышать 10 МБ");
        }

        String contentType = file.getContentType() == null
                ? ""
                : file.getContentType().toLowerCase(Locale.ROOT);
        String extension = ALLOWED_TYPES.get(contentType);
        if (extension == null) {
            throw new InvalidPhotoException("Поддерживаются только JPEG, PNG и WebP");
        }

        String objectKey = "properties/%s/%s.%s".formatted(propertyId, UUID.randomUUID(), extension);
        try (InputStream input = file.getInputStream()) {
            s3.putObject(
                    PutObjectRequest.builder()
                            .bucket(props.bucket())
                            .key(objectKey)
                            .contentType(contentType)
                            .contentLength(file.getSize())
                            .build(),
                    RequestBody.fromInputStream(input, file.getSize()));
        } catch (IOException | SdkException e) {
            throw new PhotoStorageException("Не удалось загрузить фотографию в хранилище", e);
        }

        return new StoredPhoto(objectKey, publicUrl(objectKey));
    }

    /** Удаляет объект по ключу; используется при откате неудачной загрузки и удалении фото. */
    public void delete(String objectKey) {
        try {
            s3.deleteObject(DeleteObjectRequest.builder().bucket(props.bucket()).key(objectKey).build());
        } catch (SdkException e) {
            throw new PhotoStorageException("Не удалось удалить фотографию из хранилища", e);
        }
    }

    public void deleteByUrl(String fileUrl) {
        delete(objectKeyFromUrl(fileUrl));
    }

    public String objectKeyFromUrl(String fileUrl) {
        String prefix = publicBase() + "/" + props.bucket() + "/";
        if (fileUrl == null || !fileUrl.startsWith(prefix)) {
            throw new PhotoStorageException("Некорректный URL фотографии", null);
        }
        return fileUrl.substring(prefix.length());
    }

    private String publicUrl(String objectKey) {
        return publicBase() + "/" + props.bucket() + "/" + objectKey;
    }

    private String publicBase() {
        String base = props.publicUrl();
        if (base == null || base.isBlank()) {
            base = props.endpoint();
        }
        return base.replaceAll("/+$", "");
    }

    public record StoredPhoto(String objectKey, String url) {}
}
