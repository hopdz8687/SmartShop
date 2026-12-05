package com.smartshop.modules.media.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.modules.media.config.MediaUploadProperties;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaType;
import com.smartshop.modules.media.entity.MediaVisibility;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;

@Service
public class MediaValidationService {

    private static final int MAGIC_HEADER_READ_BYTES = 64;

    private final MediaUploadProperties uploadProperties;

    public MediaValidationService(MediaUploadProperties uploadProperties) {
        this.uploadProperties = uploadProperties;
    }

    public ValidatedMediaUpload validateForUpload(MultipartFile file, MediaPurpose purpose) {
        if (purpose == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "MEDIA_INVALID_PURPOSE", "Media purpose is required");
        }
        if (file == null || file.isEmpty() || file.getSize() <= 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "MEDIA_EMPTY_FILE", "Uploaded file must not be empty");
        }

        byte[] header = readHeaderBytes(file);
        DetectedFormat detected = detectFormat(header);
        if (detected == null) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "MEDIA_UNSUPPORTED_FORMAT",
                "Unsupported file format. Allowed images: JPG, PNG, WebP. Allowed videos: MP4, WebM"
            );
        }

        validateDeclaredContentType(file.getContentType(), detected.mimeType());
        validatePurposeCompatibility(purpose, detected.mediaType());
        validateSizeLimit(detected.mediaType(), file.getSize());

        MediaVisibility visibility = resolveVisibility(purpose);
        String sanitizedFilename = sanitizeFilename(file.getOriginalFilename());
        String storageKey = buildStorageKey(visibility, purpose, detected.extension());

        return new ValidatedMediaUpload(
            visibility,
            purpose,
            detected.mediaType(),
            detected.mimeType(),
            sanitizedFilename,
            storageKey,
            file.getSize()
        );
    }

    public MediaVisibility resolveVisibility(MediaPurpose purpose) {
        return switch (purpose) {
            case RETURN_EVIDENCE, CHAT_MEDIA -> MediaVisibility.PRIVATE;
            case USER_AVATAR, STORE_LOGO, STORE_COVER, PRODUCT_IMAGE, PRODUCT_REVIEW, STORE_REVIEW, VIDEO_SHOPPING, SOCIAL_POST, SOCIAL_COMMENT, VIDEO_COMMENT ->
                MediaVisibility.PUBLIC;
        };
    }

    public String sanitizeFilename(String rawFilename) {
        if (rawFilename == null || rawFilename.isBlank()) {
            return "file";
        }
        String name = rawFilename.replace('\\', '/');
        int lastSlash = name.lastIndexOf('/');
        if (lastSlash >= 0) {
            name = name.substring(lastSlash + 1);
        }
        name = name.replaceAll("[\\p{Cntrl}]", "")
            .replaceAll("[^a-zA-Z0-9._-]", "_")
            .replaceAll("_+", "_")
            .replaceAll("^\\.+", "");
        if (name.isBlank()) {
            return "file";
        }
        return name.length() > 255 ? name.substring(0, 255) : name;
    }

    private byte[] readHeaderBytes(MultipartFile file) {
        try (InputStream is = file.getInputStream()) {
            byte[] buffer = new byte[MAGIC_HEADER_READ_BYTES];
            int totalRead = 0;
            while (totalRead < MAGIC_HEADER_READ_BYTES) {
                int read = is.read(buffer, totalRead, MAGIC_HEADER_READ_BYTES - totalRead);
                if (read == -1) {
                    break;
                }
                totalRead += read;
            }
            if (totalRead == 0) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "MEDIA_EMPTY_FILE", "Uploaded file must not be empty");
            }
            if (totalRead == MAGIC_HEADER_READ_BYTES) {
                return buffer;
            }
            byte[] exact = new byte[totalRead];
            System.arraycopy(buffer, 0, exact, 0, totalRead);
            return exact;
        } catch (IOException ex) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "MEDIA_UNREADABLE_FILE", "Failed to read uploaded file");
        }
    }

    private DetectedFormat detectFormat(byte[] b) {
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return new DetectedFormat(MediaType.IMAGE, "image/jpeg", "jpg");
        }
        if (b.length >= 8
            && (b[0] & 0xFF) == 0x89 && b[1] == 0x50 && b[2] == 0x4E && b[3] == 0x47
            && b[4] == 0x0D && b[5] == 0x0A && b[6] == 0x1A && b[7] == 0x0A) {
            return new DetectedFormat(MediaType.IMAGE, "image/png", "png");
        }
        if (b.length >= 12
            && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
            && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            return new DetectedFormat(MediaType.IMAGE, "image/webp", "webp");
        }
        if (b.length >= 12
            && b[4] == 'f' && b[5] == 't' && b[6] == 'y' && b[7] == 'p') {
            return new DetectedFormat(MediaType.VIDEO, "video/mp4", "mp4");
        }
        if (b.length >= 4
            && (b[0] & 0xFF) == 0x1A && (b[1] & 0xFF) == 0x45
            && (b[2] & 0xFF) == 0xDF && (b[3] & 0xFF) == 0xA3) {
            String headerAscii = new String(b, StandardCharsets.US_ASCII).toLowerCase(Locale.ROOT);
            if (headerAscii.contains("webm")) {
                return new DetectedFormat(MediaType.VIDEO, "video/webm", "webm");
            }
        }
        return null;
    }

    private void validateDeclaredContentType(String declaredContentType, String detectedMime) {
        if (declaredContentType == null || declaredContentType.isBlank()) {
            return;
        }
        String normalized = declaredContentType.trim().toLowerCase(Locale.ROOT);
        int semicolon = normalized.indexOf(';');
        if (semicolon >= 0) {
            normalized = normalized.substring(0, semicolon).trim();
        }
        if (normalized.isEmpty() || "application/octet-stream".equals(normalized)) {
            return;
        }
        if ("image/jpg".equals(normalized)) {
            normalized = "image/jpeg";
        }
        if (!normalized.equals(detectedMime)) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "MEDIA_MIME_MISMATCH",
                "File content does not match declared MIME type"
            );
        }
    }

    private void validatePurposeCompatibility(MediaPurpose purpose, MediaType mediaType) {
        boolean allowed = switch (purpose) {
            case USER_AVATAR, STORE_LOGO, STORE_COVER, PRODUCT_IMAGE -> mediaType == MediaType.IMAGE;
            case PRODUCT_REVIEW, STORE_REVIEW, RETURN_EVIDENCE, CHAT_MEDIA, SOCIAL_POST, SOCIAL_COMMENT, VIDEO_COMMENT ->
                mediaType == MediaType.IMAGE || mediaType == MediaType.VIDEO;
            case VIDEO_SHOPPING -> mediaType == MediaType.VIDEO;
        };
        if (!allowed) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "MEDIA_PURPOSE_TYPE_MISMATCH",
                "Media type " + mediaType + " is not allowed for purpose " + purpose
            );
        }
    }

    private void validateSizeLimit(MediaType mediaType, long sizeBytes) {
        long maxBytes = mediaType == MediaType.IMAGE
            ? uploadProperties.getMaxImageBytes()
            : uploadProperties.getMaxVideoBytes();
        if (sizeBytes > maxBytes) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "MEDIA_FILE_TOO_LARGE",
                mediaType == MediaType.IMAGE
                    ? "Image size exceeds maximum allowed 5 MB"
                    : "Video size exceeds maximum allowed 50 MB"
            );
        }
    }

    private String buildStorageKey(MediaVisibility visibility, MediaPurpose purpose, String extension) {
        String visibilityPrefix = visibility == MediaVisibility.PUBLIC ? "public" : "private";
        String purposeSegment = purpose.name().toLowerCase(Locale.ROOT).replace('_', '-');
        return visibilityPrefix + "/" + purposeSegment + "/" + UUID.randomUUID() + "." + extension;
    }

    private record DetectedFormat(MediaType mediaType, String mimeType, String extension) {
    }

    public record ValidatedMediaUpload(
        MediaVisibility visibility,
        MediaPurpose purpose,
        MediaType mediaType,
        String mimeType,
        String sanitizedFilename,
        String storageKey,
        long expectedSizeBytes
    ) {
    }
}
