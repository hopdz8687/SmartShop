package com.smartshop.modules.media.storage;

import com.smartshop.modules.media.config.MediaR2Properties;
import com.smartshop.modules.media.entity.MediaVisibility;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;

public class CloudflareR2StorageProvider implements StorageProvider {

    private static final Logger log = LoggerFactory.getLogger(CloudflareR2StorageProvider.class);

    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final MediaR2Properties properties;

    public CloudflareR2StorageProvider(
        S3Client s3Client,
        S3Presigner s3Presigner,
        MediaR2Properties properties
    ) {
        this.s3Client = s3Client;
        this.s3Presigner = s3Presigner;
        this.properties = properties;
    }

    @Override
    public StoragePutResult putObject(StoragePutRequest request) {
        if (request == null || request.getInputStream() == null) {
            throw new MediaStorageException(
                HttpStatus.BAD_REQUEST,
                "MEDIA_STORAGE_INVALID_REQUEST",
                "Storage upload request and input stream are required"
            );
        }
        if (request.getContentLength() <= 0) {
            throw new MediaStorageException(
                HttpStatus.BAD_REQUEST,
                "MEDIA_STORAGE_INVALID_REQUEST",
                "Content length must be greater than zero"
            );
        }

        String bucket = resolveBucket(request.getVisibility());
        String key = normalizeKey(request.getStorageKey());
        Duration timeout = Duration.ofSeconds(Math.max(1, properties.getUploadTimeoutSeconds()));

        PutObjectRequest.Builder putBuilder = PutObjectRequest.builder()
            .bucket(bucket)
            .key(key)
            .contentLength(request.getContentLength())
            .overrideConfiguration(cfg -> cfg
                .apiCallTimeout(timeout)
                .apiCallAttemptTimeout(timeout)
            );

        if (request.getContentType() != null && !request.getContentType().isBlank()) {
            putBuilder.contentType(request.getContentType().trim());
        }
        Map<String, String> metadata = request.getMetadata();
        if (metadata != null && !metadata.isEmpty()) {
            putBuilder.metadata(metadata);
        }

        try (InputStream stream = request.getInputStream()) {
            PutObjectResponse response = s3Client.putObject(
                putBuilder.build(),
                RequestBody.fromInputStream(stream, request.getContentLength())
            );
            return new StoragePutResult(bucket, key, response.eTag());
        } catch (SdkException ex) {
            log.error("Failed to upload object to R2 bucket={}, key={}", bucket, key, ex);
            throw new MediaStorageException(
                HttpStatus.BAD_GATEWAY,
                "MEDIA_STORAGE_UPLOAD_FAILED",
                "Failed to upload media object to storage",
                ex
            );
        } catch (IOException ex) {
            log.warn("Failed to close upload input stream for key={}", key, ex);
            throw new MediaStorageException(
                HttpStatus.BAD_GATEWAY,
                "MEDIA_STORAGE_UPLOAD_FAILED",
                "Failed to finalize media upload stream",
                ex
            );
        }
    }

    @Override
    public void deleteObject(MediaVisibility visibility, String storageKey) {
        String bucket = resolveBucket(visibility);
        String key = normalizeKey(storageKey);
        try {
            s3Client.deleteObject(DeleteObjectRequest.builder()
                .bucket(bucket)
                .key(key)
                .build());
        } catch (NoSuchKeyException ex) {
            log.debug("R2 object already absent during delete: bucket={}, key={}", bucket, key);
        } catch (S3Exception ex) {
            if (ex.statusCode() == 404) {
                log.debug("R2 object returned 404 during delete (idempotent): bucket={}, key={}", bucket, key);
                return;
            }
            log.error("Failed to delete object from R2 bucket={}, key={}, status={}", bucket, key, ex.statusCode(), ex);
            throw new MediaStorageException(
                HttpStatus.BAD_GATEWAY,
                "MEDIA_STORAGE_DELETE_FAILED",
                "Failed to delete media object from storage",
                ex
            );
        } catch (SdkException ex) {
            log.error("Failed to delete object from R2 bucket={}, key={}", bucket, key, ex);
            throw new MediaStorageException(
                HttpStatus.BAD_GATEWAY,
                "MEDIA_STORAGE_DELETE_FAILED",
                "Failed to delete media object from storage",
                ex
            );
        }
    }

    @Override
    public String generatePresignedGetUrl(MediaVisibility visibility, String storageKey, Duration ttl) {
        String bucket = resolveBucket(visibility);
        String key = normalizeKey(storageKey);
        Duration effectiveTtl = (ttl != null && !ttl.isNegative() && !ttl.isZero())
            ? ttl
            : Duration.ofSeconds(Math.max(1, properties.getSignedUrlTtlSeconds()));

        try {
            GetObjectRequest getObjectRequest = GetObjectRequest.builder()
                .bucket(bucket)
                .key(key)
                .build();

            GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                .signatureDuration(effectiveTtl)
                .getObjectRequest(getObjectRequest)
                .build();

            PresignedGetObjectRequest presigned = s3Presigner.presignGetObject(presignRequest);
            return presigned.url().toString();
        } catch (SdkException ex) {
            log.error("Failed to generate presigned URL for bucket={}, key={}", bucket, key, ex);
            throw new MediaStorageException(
                HttpStatus.BAD_GATEWAY,
                "MEDIA_STORAGE_PRESIGN_FAILED",
                "Failed to generate signed media access URL",
                ex
            );
        }
    }

    @Override
    public String buildPublicUrl(String storageKey) {
        String baseUrl = properties.getPublicBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new MediaStorageException(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "MEDIA_STORAGE_MISCONFIGURED",
                "Public media base URL is not configured"
            );
        }
        String normalizedBase = stripTrailingSlashes(baseUrl.trim());
        String normalizedKey = normalizeKey(storageKey);
        return normalizedBase + "/" + normalizedKey;
    }

    @Override
    public Optional<StorageObjectMetadata> headObject(MediaVisibility visibility, String storageKey) {
        String bucket = resolveBucket(visibility);
        String key = normalizeKey(storageKey);
        try {
            HeadObjectResponse response = s3Client.headObject(HeadObjectRequest.builder()
                .bucket(bucket)
                .key(key)
                .build());
            long length = response.contentLength() != null ? response.contentLength() : 0L;
            return Optional.of(new StorageObjectMetadata(
                bucket,
                key,
                length,
                response.contentType(),
                response.eTag()
            ));
        } catch (NoSuchKeyException ex) {
            return Optional.empty();
        } catch (S3Exception ex) {
            if (ex.statusCode() == 404) {
                return Optional.empty();
            }
            log.error("Failed to head object in R2 bucket={}, key={}, status={}", bucket, key, ex.statusCode(), ex);
            throw new MediaStorageException(
                HttpStatus.BAD_GATEWAY,
                "MEDIA_STORAGE_HEAD_FAILED",
                "Failed to inspect media object in storage",
                ex
            );
        } catch (SdkException ex) {
            log.error("Failed to head object in R2 bucket={}, key={}", bucket, key, ex);
            throw new MediaStorageException(
                HttpStatus.BAD_GATEWAY,
                "MEDIA_STORAGE_HEAD_FAILED",
                "Failed to inspect media object in storage",
                ex
            );
        }
    }

    @Override
    public StorageListPage listObjects(MediaVisibility visibility, String continuationToken, int maxKeys) {
        String bucket = resolveBucket(visibility);
        int boundedMaxKeys = Math.max(1, Math.min(1000, maxKeys));
        try {
            ListObjectsV2Request.Builder builder = ListObjectsV2Request.builder()
                .bucket(bucket)
                .maxKeys(boundedMaxKeys);
            if (continuationToken != null && !continuationToken.isBlank()) {
                builder.continuationToken(continuationToken);
            }
            ListObjectsV2Response response = s3Client.listObjectsV2(builder.build());
            java.util.List<StorageObjectSummary> items = response.contents().stream()
                .map(obj -> new StorageObjectSummary(
                    obj.key(),
                    obj.lastModified(),
                    obj.size() != null ? obj.size() : 0L
                ))
                .toList();
            return new StorageListPage(
                items,
                response.nextContinuationToken(),
                Boolean.TRUE.equals(response.isTruncated())
            );
        } catch (SdkException ex) {
            log.error("Failed to list objects in R2 bucket={}", bucket, ex);
            throw new MediaStorageException(
                HttpStatus.BAD_GATEWAY,
                "MEDIA_STORAGE_LIST_FAILED",
                "Failed to list media objects from storage",
                ex
            );
        }
    }

    private String resolveBucket(MediaVisibility visibility) {
        if (visibility == null) {
            throw new MediaStorageException(
                HttpStatus.BAD_REQUEST,
                "MEDIA_STORAGE_INVALID_REQUEST",
                "Media visibility is required"
            );
        }
        String bucket = switch (visibility) {
            case PUBLIC -> properties.getPublicBucket();
            case PRIVATE -> properties.getPrivateBucket();
        };
        if (bucket == null || bucket.isBlank()) {
            throw new MediaStorageException(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "MEDIA_STORAGE_MISCONFIGURED",
                "Bucket for visibility " + visibility + " is not configured"
            );
        }
        return bucket.trim();
    }

    private String normalizeKey(String storageKey) {
        if (storageKey == null || storageKey.isBlank()) {
            throw new MediaStorageException(
                HttpStatus.BAD_REQUEST,
                "MEDIA_STORAGE_INVALID_REQUEST",
                "Storage key must not be blank"
            );
        }
        String key = storageKey.trim();
        while (key.startsWith("/")) {
            key = key.substring(1);
        }
        if (key.isBlank()) {
            throw new MediaStorageException(
                HttpStatus.BAD_REQUEST,
                "MEDIA_STORAGE_INVALID_REQUEST",
                "Storage key must not be blank"
            );
        }
        return key;
    }

    private String stripTrailingSlashes(String url) {
        String result = url;
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }
}
