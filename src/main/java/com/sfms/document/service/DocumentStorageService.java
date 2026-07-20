package com.sfms.document.service;


import com.sfms.common.exception.ResourceNotFoundException;
import com.sfms.document.entity.Document;
import com.sfms.document.entity.DocumentType;
import com.sfms.document.repository.DocumentRepository;
import com.sfms.iam.entity.User;
import com.sfms.iam.repository.UserRepository;
import java.io.IOException;
import java.io.InputStream;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

@Service
@RequiredArgsConstructor
public class DocumentStorageService {

    private static final Logger log = LoggerFactory.getLogger(DocumentStorageService.class);

    private final S3Client s3Client;
    private final FileValidationService fileValidationService;
    private final ImageProcessingService imageProcessingService;
    private final DocumentRepository documentRepository;
    private final UserRepository userRepository;

    @Value("${cloud.aws.s3.bucket:sfms-documents-local}")
    private String bucketName;

    @Transactional
    public Document uploadDocument(MultipartFile file, DocumentType documentType, String referenceEntityType, String referenceEntityId, UUID uploaderUserId) {
        log.info("Initiating upload. Type: {}, RefType: {}, RefId: {}", documentType, referenceEntityType, referenceEntityId);

        // 1. Validation (MIME list based on documentType)
        fileValidationService.validateFile(file, documentType);

        User uploader = userRepository.findById(uploaderUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Uploader user not found"));

        // 2. Generate Object Keys
        String originalFilename = file.getOriginalFilename();
        String extension = originalFilename != null && originalFilename.contains(".")
                ? originalFilename.substring(originalFilename.lastIndexOf("."))
                : "";
        String baseKey = String.format("%s/%s/%s", referenceEntityType.toLowerCase(), referenceEntityId, UUID.randomUUID());
        String storageKey = baseKey + extension;
        String thumbnailStorageKey = null;

        // 3. Upload Original to Object Storage
        uploadToObjectStorage(storageKey, file.getContentType(), getInputStreamSafe(file), file.getSize());

        // 4. Process & Upload Thumbnail (FILE-UP-004)
        if (imageProcessingService.isImageMimeType(file.getContentType())) {
            InputStream thumbStream = imageProcessingService.generateThumbnail(getInputStreamSafe(file), file.getContentType());
            if (thumbStream != null) {
                thumbnailStorageKey = baseKey + "_thumb.jpg";
                try {
                    uploadToObjectStorage(thumbnailStorageKey, "image/jpeg", thumbStream, thumbStream.available());
                } catch (IOException e) {
                    log.warn("Could not determine available bytes for thumbnail, continuing without it.", e);
                    thumbnailStorageKey = null;
                }
            }
        }

        // 5. Save Document Record
        Document document = Document.builder()
                .documentType(documentType)
                .referenceEntityType(referenceEntityType)
                .referenceEntityId(referenceEntityId)
                .storageKey(storageKey)
                .thumbnailStorageKey(thumbnailStorageKey)
                .uploadedBy(uploader)
                .build();

        return documentRepository.save(document);
    }

    private InputStream getInputStreamSafe(MultipartFile file) {
        try {
            return file.getInputStream();
        } catch (IOException e) {
            throw new RuntimeException("Failed to read file input stream", e);
        }
    }

    private void uploadToObjectStorage(String key, String contentType, InputStream stream, long contentLength) {
        try {
            PutObjectRequest request = PutObjectRequest.builder()
                    .bucket(bucketName)
                    .key(key)
                    .contentType(contentType)
                    .build();
            s3Client.putObject(request, RequestBody.fromInputStream(stream, contentLength));
        } catch (Exception e) {
            log.error("Failed to upload object to S3 bucket {}: {}", bucketName, key, e);
            throw new RuntimeException("Cloud storage upload failed.", e);
        }
    }
}