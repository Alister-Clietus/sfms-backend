package com.sfms.document.service;


import com.sfms.common.exception.ResourceNotFoundException;
import com.sfms.document.entity.Document;
import com.sfms.document.repository.DocumentRepository;
import com.sfms.iam.entity.User;
import com.sfms.iam.repository.UserRepository;
import java.io.IOException;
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
    private final DocumentRepository documentRepository;
    private final UserRepository userRepository;

    @Value("${cloud.aws.s3.bucket:sfms-documents-local}")
    private String bucketName;

    /**
     * Validates, stores in S3, and records a Document entity.
     * Note: Access Control constraints (Day 9) are deferred; today is a minimal upload slice.
     */
    @Transactional
    public Document uploadDocument(MultipartFile file, String documentType, String referenceEntityType, String referenceEntityId, UUID uploaderUserId) {
        log.info("Initiating upload for DocumentType: {}, RefType: {}, RefId: {}", documentType, referenceEntityType, referenceEntityId);

        // 1. Strict File Validation (SEC-019)
        fileValidationService.validateFile(file);

        User uploader = userRepository.findById(uploaderUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Uploader user not found"));

        // 2. Generate secure unique storage key
        String originalFilename = file.getOriginalFilename();
        String extension = originalFilename != null && originalFilename.contains(".")
                ? originalFilename.substring(originalFilename.lastIndexOf("."))
                : "";
        String storageKey = String.format("%s/%s/%s%s", referenceEntityType.toLowerCase(), referenceEntityId, UUID.randomUUID(), extension);

        // 3. Upload to S3/MinIO
        try {
            PutObjectRequest putObjectRequest = PutObjectRequest.builder()
                    .bucket(bucketName)
                    .key(storageKey)
                    .contentType(file.getContentType())
                    .build();

            s3Client.putObject(putObjectRequest, RequestBody.fromInputStream(file.getInputStream(), file.getSize()));
            log.debug("Successfully uploaded file to object storage: {}", storageKey);

        } catch (IOException e) {
            log.error("Failed to read multipart file during upload", e);
            throw new RuntimeException("Failed to process file for storage.", e);
        } catch (Exception e) {
            log.error("Failed to upload object to S3 bucket {}", bucketName, e);
            throw new RuntimeException("Cloud storage upload failed.", e);
        }

        // 4. Save Polymorphic Document Record
        Document document = Document.builder()
                .documentType(documentType)
                .referenceEntityType(referenceEntityType)
                .referenceEntityId(referenceEntityId)
                .storageKey(storageKey)
                .uploadedBy(uploader)
                .build();

        Document savedDoc = documentRepository.save(document);
        log.info("Document entity recorded with ID: {}", savedDoc.getId());

        return savedDoc;
    }
}