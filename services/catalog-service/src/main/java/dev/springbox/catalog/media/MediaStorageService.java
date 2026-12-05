package dev.springbox.catalog.media;

import dev.springbox.catalog.product.MediaType;

public interface MediaStorageService {

    PresignResult generateUploadUrl(String fileName, String contentType, MediaType mediaType);

    record PresignResult(String s3Key, String uploadUrl, String publicUrl, long expiresInSeconds) {
    }
}
