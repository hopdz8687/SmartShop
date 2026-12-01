package com.smartshop.modules.media.storage;

import com.smartshop.modules.media.config.MediaR2Properties;
import com.smartshop.modules.media.entity.MediaVisibility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Object;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CloudflareR2StorageProviderTest {

    @Mock
    private S3Client s3Client;

    @Mock
    private S3Presigner s3Presigner;

    private MediaR2Properties properties;
    private CloudflareR2StorageProvider provider;

    @BeforeEach
    void setUp() {
        properties = new MediaR2Properties();
        properties.setEnabled(true);
        properties.setAccountId("acc-123");
        properties.setPublicBucket("smartshop-public");
        properties.setPrivateBucket("smartshop-private");
        properties.setPublicBaseUrl("https://cdn.smartshop.vn/");
        properties.setUploadTimeoutSeconds(300);
        properties.setSignedUrlTtlSeconds(600);

        provider = new CloudflareR2StorageProvider(s3Client, s3Presigner, properties);
    }

    @Test
    void putObjectSelectsPublicOrPrivateBucketSendsMetadataAndClosesStream() {
        when(s3Client.putObject(any(PutObjectRequest.class), any(RequestBody.class)))
            .thenReturn(PutObjectResponse.builder().eTag("\"etag-1\"").build());

        AtomicBoolean closed = new AtomicBoolean(false);
        byte[] data = "image-bytes".getBytes(StandardCharsets.UTF_8);
        InputStream trackedStream = new ByteArrayInputStream(data) {
            @Override
            public void close() throws IOException {
                closed.set(true);
                super.close();
            }
        };

        StoragePutResult publicResult = provider.putObject(StoragePutRequest.builder()
            .visibility(MediaVisibility.PUBLIC)
            .storageKey("/products/item-1.webp")
            .inputStream(trackedStream)
            .contentLength(data.length)
            .contentType("image/webp")
            .metadata(Map.of("purpose", "PRODUCT_IMAGE"))
            .build());

        ArgumentCaptor<PutObjectRequest> captor = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(s3Client).putObject(captor.capture(), any(RequestBody.class));
        PutObjectRequest captured = captor.getValue();

        assertThat(captured.bucket()).isEqualTo("smartshop-public");
        assertThat(captured.key()).isEqualTo("products/item-1.webp");
        assertThat(captured.contentType()).isEqualTo("image/webp");
        assertThat(captured.contentLength()).isEqualTo(data.length);
        assertThat(captured.metadata()).containsEntry("purpose", "PRODUCT_IMAGE");
        assertThat(captured.overrideConfiguration()).isPresent();
        assertThat(captured.overrideConfiguration().get().apiCallTimeout()).contains(Duration.ofSeconds(300));
        assertThat(captured.overrideConfiguration().get().apiCallAttemptTimeout()).contains(Duration.ofSeconds(300));
        assertThat(closed).isTrue();
        assertThat(publicResult.bucket()).isEqualTo("smartshop-public");
        assertThat(publicResult.storageKey()).isEqualTo("products/item-1.webp");
        assertThat(publicResult.eTag()).isEqualTo("\"etag-1\"");
    }

    @Test
    void headObjectSelectsPrivateBucketAndHandlesMissingObject() {
        when(s3Client.headObject(any(HeadObjectRequest.class)))
            .thenReturn(HeadObjectResponse.builder()
                .contentLength(1024L)
                .contentType("image/png")
                .eTag("\"etag-priv\"")
                .build());

        Optional<StorageObjectMetadata> found = provider.headObject(MediaVisibility.PRIVATE, "returns/10/proof.png");
        assertThat(found).isPresent();
        assertThat(found.get().bucket()).isEqualTo("smartshop-private");
        assertThat(found.get().storageKey()).isEqualTo("returns/10/proof.png");
        assertThat(found.get().contentLength()).isEqualTo(1024L);

        when(s3Client.headObject(any(HeadObjectRequest.class)))
            .thenThrow(NoSuchKeyException.builder().message("missing").build());

        assertThat(provider.headObject(MediaVisibility.PRIVATE, "returns/10/missing.png")).isEmpty();
    }

    @Test
    void buildPublicUrlNormalizesSlashes() {
        assertThat(provider.buildPublicUrl("/products/2026/a.webp"))
            .isEqualTo("https://cdn.smartshop.vn/products/2026/a.webp");
    }

    @Test
    void generatePresignedGetUrlUsesPrivateBucketAndTtl() throws Exception {
        PresignedGetObjectRequest presigned = mock(PresignedGetObjectRequest.class);
        when(presigned.url()).thenReturn(URI.create("https://acc-123.r2.cloudflarestorage.com/smartshop-private/returns/1.jpg?X-Amz-Expires=120").toURL());
        when(s3Presigner.presignGetObject(any(GetObjectPresignRequest.class))).thenReturn(presigned);

        String url = provider.generatePresignedGetUrl(
            MediaVisibility.PRIVATE,
            "returns/1.jpg",
            Duration.ofSeconds(120)
        );

        ArgumentCaptor<GetObjectPresignRequest> captor = ArgumentCaptor.forClass(GetObjectPresignRequest.class);
        verify(s3Presigner).presignGetObject(captor.capture());

        assertThat(captor.getValue().signatureDuration()).isEqualTo(Duration.ofSeconds(120));
        assertThat(captor.getValue().getObjectRequest().bucket()).isEqualTo("smartshop-private");
        assertThat(captor.getValue().getObjectRequest().key()).isEqualTo("returns/1.jpg");
        assertThat(url).contains("smartshop-private/returns/1.jpg");

        provider.generatePresignedGetUrl(MediaVisibility.PRIVATE, "returns/1.jpg", null);
        verify(s3Presigner, org.mockito.Mockito.times(2)).presignGetObject(captor.capture());
        assertThat(captor.getValue().signatureDuration()).isEqualTo(Duration.ofSeconds(600));
    }

    @Test
    void deleteObjectIsIdempotentOnMissingKeyAndThrowsOnServerOrConnectionError() {
        when(s3Client.deleteObject(any(DeleteObjectRequest.class)))
            .thenThrow(NoSuchKeyException.builder().message("not found").build());
        provider.deleteObject(MediaVisibility.PUBLIC, "products/absent.webp");

        when(s3Client.deleteObject(any(DeleteObjectRequest.class)))
            .thenThrow(S3Exception.builder().statusCode(404).message("NotFound").build());
        provider.deleteObject(MediaVisibility.PUBLIC, "products/absent-404.webp");

        when(s3Client.deleteObject(any(DeleteObjectRequest.class)))
            .thenThrow(S3Exception.builder().statusCode(500).message("InternalError").build());
        assertThatThrownBy(() -> provider.deleteObject(MediaVisibility.PUBLIC, "products/err.webp"))
            .isInstanceOf(MediaStorageException.class)
            .hasFieldOrPropertyWithValue("errorCode", "MEDIA_STORAGE_DELETE_FAILED");

        when(s3Client.deleteObject(any(DeleteObjectRequest.class)))
            .thenThrow(SdkClientException.builder().message("connect timed out").build());
        assertThatThrownBy(() -> provider.deleteObject(MediaVisibility.PRIVATE, "returns/err.jpg"))
            .isInstanceOf(MediaStorageException.class)
            .hasFieldOrPropertyWithValue("errorCode", "MEDIA_STORAGE_DELETE_FAILED");
    }

    @Test
    void putObjectTranslatesConnectionAndR2Errors() {
        when(s3Client.putObject(any(PutObjectRequest.class), any(RequestBody.class)))
            .thenThrow(SdkClientException.builder().message("network reset").build());

        byte[] data = "abc".getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> provider.putObject(StoragePutRequest.builder()
            .visibility(MediaVisibility.PUBLIC)
            .storageKey("products/x.jpg")
            .inputStream(new ByteArrayInputStream(data))
            .contentLength(data.length)
            .contentType("image/jpeg")
            .build()))
            .isInstanceOf(MediaStorageException.class)
            .hasFieldOrPropertyWithValue("errorCode", "MEDIA_STORAGE_UPLOAD_FAILED");
    }

    @Test
    void listObjectsPaginatesAndTranslatesErrors() {
        java.time.Instant modified = java.time.Instant.parse("2026-11-30T10:00:00Z");
        when(s3Client.listObjectsV2(any(ListObjectsV2Request.class)))
            .thenReturn(ListObjectsV2Response.builder()
                .contents(S3Object.builder().key("public/a.jpg").lastModified(modified).size(120L).build())
                .nextContinuationToken("tok-2")
                .isTruncated(true)
                .build());

        StorageListPage page = provider.listObjects(MediaVisibility.PUBLIC, "tok-1", 100);
        assertThat(page.truncated()).isTrue();
        assertThat(page.nextContinuationToken()).isEqualTo("tok-2");
        assertThat(page.objects()).containsExactly(new StorageObjectSummary("public/a.jpg", modified, 120L));

        when(s3Client.listObjectsV2(any(ListObjectsV2Request.class)))
            .thenThrow(SdkClientException.builder().message("list timeout").build());
        assertThatThrownBy(() -> provider.listObjects(MediaVisibility.PRIVATE, null, 100))
            .isInstanceOf(MediaStorageException.class)
            .hasFieldOrPropertyWithValue("errorCode", "MEDIA_STORAGE_LIST_FAILED");
    }
}
