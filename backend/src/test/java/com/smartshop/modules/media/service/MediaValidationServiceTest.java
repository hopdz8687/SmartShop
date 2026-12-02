package com.smartshop.modules.media.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.modules.media.config.MediaUploadProperties;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaType;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.service.MediaValidationService.ValidatedMediaUpload;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MediaValidationServiceTest {

    private MediaValidationService validationService;

    @BeforeEach
    void setUp() {
        validationService = new MediaValidationService(new MediaUploadProperties());
    }

    @Test
    void validatesSupportedImagesAndGeneratesUuidStorageKey() {
        byte[] jpegBytes = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10};
        MockMultipartFile jpeg = new MockMultipartFile(
            "file",
            "../../secret/../my photo (1).jpg",
            "image/jpeg",
            jpegBytes
        );

        ValidatedMediaUpload result = validationService.validateForUpload(jpeg, MediaPurpose.PRODUCT_IMAGE);
        assertThat(result.mediaType()).isEqualTo(MediaType.IMAGE);
        assertThat(result.mimeType()).isEqualTo("image/jpeg");
        assertThat(result.visibility()).isEqualTo(MediaVisibility.PUBLIC);
        assertThat(result.sanitizedFilename()).isEqualTo("my_photo_1_.jpg");
        assertThat(result.storageKey()).startsWith("public/product-image/");
        assertThat(result.storageKey()).endsWith(".jpg");
        assertThat(result.storageKey()).doesNotContain("my_photo");
    }

    @Test
    void validatesPngWebpMp4AndWebmMagicBytes() {
        byte[] pngBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00};
        ValidatedMediaUpload png = validationService.validateForUpload(
            new MockMultipartFile("file", "a.png", "image/png", pngBytes),
            MediaPurpose.USER_AVATAR
        );
        assertThat(png.mimeType()).isEqualTo("image/png");
        assertThat(png.mediaType()).isEqualTo(MediaType.IMAGE);

        byte[] webpBytes = new byte[]{'R', 'I', 'F', 'F', 0x24, 0x00, 0x00, 0x00, 'W', 'E', 'B', 'P', 0x00};
        ValidatedMediaUpload webp = validationService.validateForUpload(
            new MockMultipartFile("file", "a.webp", "image/webp", webpBytes),
            MediaPurpose.STORE_LOGO
        );
        assertThat(webp.mimeType()).isEqualTo("image/webp");

        byte[] mp4Bytes = new byte[]{0x00, 0x00, 0x00, 0x18, 'f', 't', 'y', 'p', 'i', 's', 'o', 'm'};
        ValidatedMediaUpload mp4 = validationService.validateForUpload(
            new MockMultipartFile("file", "clip.mp4", "video/mp4", mp4Bytes),
            MediaPurpose.PRODUCT_REVIEW
        );
        assertThat(mp4.mimeType()).isEqualTo("video/mp4");
        assertThat(mp4.mediaType()).isEqualTo(MediaType.VIDEO);
        assertThat(mp4.visibility()).isEqualTo(MediaVisibility.PUBLIC);

        byte[] webmBytes = new byte[]{0x1A, 0x45, (byte) 0xDF, (byte) 0xA3, 0x01, 0x42, (byte) 0x82, 0x04, 'w', 'e', 'b', 'm'};
        ValidatedMediaUpload webm = validationService.validateForUpload(
            new MockMultipartFile("file", "proof.webm", "video/webm", webmBytes),
            MediaPurpose.RETURN_EVIDENCE
        );
        assertThat(webm.mimeType()).isEqualTo("video/webm");
        assertThat(webm.mediaType()).isEqualTo(MediaType.VIDEO);
        assertThat(webm.visibility()).isEqualTo(MediaVisibility.PRIVATE);
        assertThat(webm.storageKey()).startsWith("private/return-evidence/");
    }

    @Test
    void rejectsEmptyUnsupportedMimeMismatchAndOversize() {
        MockMultipartFile empty = new MockMultipartFile("file", "empty.jpg", "image/jpeg", new byte[0]);
        assertThatThrownBy(() -> validationService.validateForUpload(empty, MediaPurpose.USER_AVATAR))
            .isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "MEDIA_EMPTY_FILE");

        MockMultipartFile text = new MockMultipartFile(
            "file",
            "note.txt",
            "text/plain",
            "hello world".getBytes(StandardCharsets.UTF_8)
        );
        assertThatThrownBy(() -> validationService.validateForUpload(text, MediaPurpose.USER_AVATAR))
            .isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "MEDIA_UNSUPPORTED_FORMAT");

        byte[] jpegHeader = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0};
        MockMultipartFile spoofedPng = new MockMultipartFile("file", "fake.png", "image/png", jpegHeader);
        assertThatThrownBy(() -> validationService.validateForUpload(spoofedPng, MediaPurpose.USER_AVATAR))
            .isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "MEDIA_MIME_MISMATCH");

        MediaUploadProperties tight = new MediaUploadProperties();
        tight.setMaxImageBytes(4);
        MediaValidationService tightValidator = new MediaValidationService(tight);
        MockMultipartFile bigImage = new MockMultipartFile("file", "big.jpg", "image/jpeg", jpegHeader);
        assertThat(bigImage.getSize()).isEqualTo(4);

        byte[] fiveBytes = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00};
        MockMultipartFile tooBig = new MockMultipartFile("file", "big.jpg", "image/jpeg", fiveBytes);
        assertThatThrownBy(() -> tightValidator.validateForUpload(tooBig, MediaPurpose.USER_AVATAR))
            .isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "MEDIA_FILE_TOO_LARGE");
    }

    @Test
    void rejectsVideoForImageOnlyPurposesAndAllowsVideoForReviewAndReturn() {
        byte[] mp4Bytes = new byte[]{0x00, 0x00, 0x00, 0x18, 'f', 't', 'y', 'p', 'm', 'p', '4', '2'};
        MockMultipartFile mp4 = new MockMultipartFile("file", "clip.mp4", "video/mp4", mp4Bytes);

        for (MediaPurpose imageOnly : new MediaPurpose[]{
            MediaPurpose.USER_AVATAR,
            MediaPurpose.STORE_LOGO,
            MediaPurpose.STORE_COVER,
            MediaPurpose.PRODUCT_IMAGE
        }) {
            assertThatThrownBy(() -> validationService.validateForUpload(mp4, imageOnly))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", "MEDIA_PURPOSE_TYPE_MISMATCH");
        }

        assertThat(validationService.validateForUpload(mp4, MediaPurpose.PRODUCT_REVIEW).mediaType())
            .isEqualTo(MediaType.VIDEO);
        assertThat(validationService.validateForUpload(mp4, MediaPurpose.STORE_REVIEW).mediaType())
            .isEqualTo(MediaType.VIDEO);
        assertThat(validationService.validateForUpload(mp4, MediaPurpose.RETURN_EVIDENCE).mediaType())
            .isEqualTo(MediaType.VIDEO);

        ValidatedMediaUpload videoShopping = validationService.validateForUpload(mp4, MediaPurpose.VIDEO_SHOPPING);
        assertThat(videoShopping.mediaType()).isEqualTo(MediaType.VIDEO);
        assertThat(videoShopping.visibility()).isEqualTo(MediaVisibility.PUBLIC);
        assertThat(videoShopping.storageKey()).startsWith("public/video-shopping/");
    }

    @Test
    void rejectsImageForVideoShoppingPurpose() {
        byte[] jpegBytes = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10};
        MockMultipartFile jpeg = new MockMultipartFile("file", "photo.jpg", "image/jpeg", jpegBytes);

        assertThatThrownBy(() -> validationService.validateForUpload(jpeg, MediaPurpose.VIDEO_SHOPPING))
            .isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "MEDIA_PURPOSE_TYPE_MISMATCH");
    }
}
