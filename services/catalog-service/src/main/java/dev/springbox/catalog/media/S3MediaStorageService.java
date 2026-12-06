package dev.springbox.catalog.media;

import dev.springbox.catalog.product.MediaType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProviderChain;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.ProcessCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

/**
 * [AWS S3 MODE]
 * Генерує тимчасові Pre-signed PUT URL для прямого завантаження фото/відео з Next.js в AWS S3
 * (паттерн Handling Large Blobs).
 */
@Service
@ConditionalOnProperty(name = "app.aws.s3.enabled", havingValue = "true")
public class S3MediaStorageService implements MediaStorageService {

    private static final Logger log = LoggerFactory.getLogger(S3MediaStorageService.class);
    private static final long EXPIRES_SECONDS = 600L;

    private final S3Presigner presigner;
    private final String bucket;
    private final String region;

    public S3MediaStorageService(
            @Value("${app.aws.region:eu-north-1}") String region,
            @Value("${app.aws.s3.bucket}") String bucket
    ) {
        this.region = region;
        this.bucket = bucket;
        this.presigner = S3Presigner.builder()
                .region(Region.of(region))
                .credentialsProvider(resolveCredentialsProvider())
                .build();
    }

    private AwsCredentialsProvider resolveCredentialsProvider() {
        var chainBuilder = AwsCredentialsProviderChain.builder()
                .addCredentialsProvider(DefaultCredentialsProvider.create());
        Path localAws = Path.of(System.getProperty("user.home"), ".local", "bin", "aws");
        if (Files.isExecutable(localAws)) {
            chainBuilder.addCredentialsProvider(
                    ProcessCredentialsProvider.builder()
                            .command(localAws.toString() + " configure export-credentials --format process")
                            .build()
            );
        }
        return chainBuilder.build();
    }

    @Override
    public PresignResult generateUploadUrl(String fileName, String contentType, MediaType mediaType) {
        String safeName = fileName.replaceAll("[^a-zA-Z0-9._-]", "_");
        String folder = mediaType == MediaType.VIDEO ? "videos" : "images";
        String key = "products/" + folder + "/" + UUID.randomUUID() + "-" + safeName;

        PutObjectRequest objectRequest = PutObjectRequest.builder()
                .bucket(bucket)
                .key(key)
                .contentType(contentType)
                .build();

        var presignRequest = PutObjectPresignRequest.builder()
                .signatureDuration(Duration.ofSeconds(EXPIRES_SECONDS))
                .putObjectRequest(objectRequest)
                .build();

        String uploadUrl = presigner.presignPutObject(presignRequest).url().toString();
        String publicUrl = "https://" + bucket + ".s3." + region + ".amazonaws.com/" + key;
        return new PresignResult(key, uploadUrl, publicUrl, EXPIRES_SECONDS);
    }

    @Override
    public String resolveReadUrl(String s3Key, String storedUrl) {
        if (s3Key == null || !s3Key.startsWith("products/")) {
            return storedUrl;
        }
        try {
            var getRequest = GetObjectRequest.builder()
                    .bucket(bucket)
                    .key(s3Key)
                    .build();
            var presignRequest = GetObjectPresignRequest.builder()
                    .signatureDuration(Duration.ofSeconds(EXPIRES_SECONDS))
                    .getObjectRequest(getRequest)
                    .build();
            return presigner.presignGetObject(presignRequest).url().toString();
        } catch (RuntimeException ex) {
            log.warn("Failed to presign S3 object '{}', falling back to storedUrl: {}", s3Key, ex.getMessage());
            return storedUrl;
        }
    }
}
