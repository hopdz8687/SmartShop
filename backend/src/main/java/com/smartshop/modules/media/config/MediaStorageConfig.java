package com.smartshop.modules.media.config;

import com.smartshop.modules.media.storage.CloudflareR2StorageProvider;
import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.media.storage.UnconfiguredStorageProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.net.URI;
import java.time.Duration;

@Configuration
public class MediaStorageConfig {

    @Configuration
    @ConditionalOnProperty(name = "app.media.r2.enabled", havingValue = "true")
    static class CloudflareR2Config {

        @Bean(destroyMethod = "close")
        public S3Client r2S3Client(MediaR2Properties properties) {
            validateR2Properties(properties);
            Duration timeout = Duration.ofSeconds(Math.max(1, properties.getUploadTimeoutSeconds()));

            return S3Client.builder()
                .endpointOverride(resolveEndpoint(properties))
                .region(Region.of(resolveRegion(properties)))
                .credentialsProvider(createCredentials(properties))
                .serviceConfiguration(S3Configuration.builder()
                    .pathStyleAccessEnabled(true)
                    .build())
                .overrideConfiguration(ClientOverrideConfiguration.builder()
                    .apiCallTimeout(timeout)
                    .apiCallAttemptTimeout(timeout)
                    .build())
                .build();
        }

        @Bean(destroyMethod = "close")
        public S3Presigner r2S3Presigner(MediaR2Properties properties) {
            validateR2Properties(properties);

            return S3Presigner.builder()
                .endpointOverride(resolveEndpoint(properties))
                .region(Region.of(resolveRegion(properties)))
                .credentialsProvider(createCredentials(properties))
                .serviceConfiguration(S3Configuration.builder()
                    .pathStyleAccessEnabled(true)
                    .build())
                .build();
        }

        @Bean
        public StorageProvider cloudflareR2StorageProvider(
            S3Client r2S3Client,
            S3Presigner r2S3Presigner,
            MediaR2Properties properties
        ) {
            return new CloudflareR2StorageProvider(r2S3Client, r2S3Presigner, properties);
        }

        private static StaticCredentialsProvider createCredentials(MediaR2Properties properties) {
            return StaticCredentialsProvider.create(
                AwsBasicCredentials.create(
                    properties.getAccessKeyId().trim(),
                    properties.getSecretAccessKey().trim()
                )
            );
        }

        private static URI resolveEndpoint(MediaR2Properties properties) {
            if (properties.getEndpoint() != null && !properties.getEndpoint().isBlank()) {
                return URI.create(properties.getEndpoint().trim());
            }
            return URI.create("https://" + properties.getAccountId().trim() + ".r2.cloudflarestorage.com");
        }

        private static String resolveRegion(MediaR2Properties properties) {
            return (properties.getRegion() != null && !properties.getRegion().isBlank())
                ? properties.getRegion().trim()
                : "auto";
        }

        private static void validateR2Properties(MediaR2Properties properties) {
            boolean hasEndpoint = properties.getEndpoint() != null && !properties.getEndpoint().isBlank();
            boolean hasAccountId = properties.getAccountId() != null && !properties.getAccountId().isBlank();
            if (!hasEndpoint && !hasAccountId) {
                throw new IllegalStateException("R2 requires either app.media.r2.endpoint or app.media.r2.account-id");
            }
            requireNonBlank(properties.getAccessKeyId(), "app.media.r2.access-key-id");
            requireNonBlank(properties.getSecretAccessKey(), "app.media.r2.secret-access-key");
            requireNonBlank(properties.getPublicBucket(), "app.media.r2.public-bucket");
            requireNonBlank(properties.getPrivateBucket(), "app.media.r2.private-bucket");
            requireNonBlank(properties.getPublicBaseUrl(), "app.media.r2.public-base-url");
        }

        private static void requireNonBlank(String value, String propertyName) {
            if (value == null || value.isBlank()) {
                throw new IllegalStateException("Missing required R2 property: " + propertyName);
            }
        }
    }

    @Bean
    @ConditionalOnProperty(name = "app.media.r2.enabled", havingValue = "false", matchIfMissing = true)
    public StorageProvider unconfiguredStorageProvider() {
        return new UnconfiguredStorageProvider();
    }
}
