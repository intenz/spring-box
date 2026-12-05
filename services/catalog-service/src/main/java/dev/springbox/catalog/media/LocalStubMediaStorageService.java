package dev.springbox.catalog.media;

import dev.springbox.catalog.product.MediaType;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * [LOCAL / TEST MODE ONLY]
 * Заглушка для генерації Pre-signed URL коли {@code app.aws.s3.enabled=false}.
 */
@Service
@ConditionalOnProperty(name = "app.aws.s3.enabled", havingValue = "false", matchIfMissing = true)
public class LocalStubMediaStorageService implements MediaStorageService {

    @Override
    public PresignResult generateUploadUrl(String fileName, String contentType, MediaType mediaType) {
        String safeName = fileName.replaceAll("[^a-zA-Z0-9._-]", "_");
        String key = "local/products/" + UUID.randomUUID() + "-" + safeName;
        String stubUrl = "https://local-s3-stub.springbox.dev/" + key;
        return new PresignResult(key, stubUrl, stubUrl, 600L);
    }
}
