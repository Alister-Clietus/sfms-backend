package com.sfms.document.service;

import com.sfms.common.exception.ResourceNotFoundException;
import com.sfms.document.entity.Document;
import com.sfms.document.entity.DocumentVersion;
import com.sfms.document.repository.DocumentRepository;
import com.sfms.document.repository.DocumentVersionRepository;
import com.sfms.iam.entity.User;
import com.sfms.iam.repository.UserRepository;
import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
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
public class DocumentVersioningService {

    private static final Logger log = LoggerFactory.getLogger(DocumentVersioningService.class);

    private final DocumentRepository documentRepository;
    private final DocumentVersionRepository documentVersionRepository;
    private final FileValidationService fileValidationService;
    private final ImageProcessingService imageProcessingService;
    private final UserRepository userRepository;
    private final S3Client s3Client;

    @Value("${cloud.aws.s3.bucket:sfms-documents-local}")
    private String bucketName;

    /**
     * Replaces an existing document with a new file.
     * The old file state is pushed to the document_versions table (FILE-VER-001).
     */
    @Transactional
    public Document replaceDocument(UUID documentId, MultipartFile newFile, UUID uploaderUserId) {
        log.info("Initiating document replacement for Document ID: {}", documentId);

        Document currentDocument = documentRepository.findById(documentId)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found"));

        if (currentDocument.isArchived()) {
            throw new IllegalStateException("Cannot replace an archived document.");
        }

        // 1. Validate new file against the existing document's type constraints
        fileValidationService.validateFile(newFile, currentDocument.getDocumentType());

        User uploader = userRepository.findById(uploaderUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Uploader user not found"));

        // 2. Snapshot current state into a new DocumentVersion record
        DocumentVersion versionSnapshot = DocumentVersion.builder()
                .document(currentDocument)
                .versionNumber(currentDocument.getCurrentVersionNumber())
                .storageKey(currentDocument.getStorageKey())
                .thumbnailStorageKey(currentDocument.getThumbnailStorageKey())
                .uploadedBy(currentDocument.getUploadedBy())
                .uploadedAt(currentDocument.getUploadedAt())
                .build();

        documentVersionRepository.save(versionSnapshot);

        // 3. Process and Upload New File
        String originalFilename = newFile.getOriginalFilename();
        String extension = originalFilename != null && originalFilename.contains(".")
                ? originalFilename.substring(originalFilename.lastIndexOf("."))
                : "";

        String baseKey = String.format("%s/%s/%s_v%d",
                currentDocument.getReferenceEntityType().toLowerCase(),
                currentDocument.getReferenceEntityId(),
                UUID.randomUUID(),
                currentDocument.getCurrentVersionNumber() + 1);

        String newStorageKey = baseKey + extension;
        String newThumbnailKey = null;

        uploadToObjectStorage(newStorageKey, newFile.getContentType(), getInputStreamSafe(newFile), newFile.getSize());

        if (imageProcessingService.isImageMimeType(newFile.getContentType())) {
            InputStream thumbStream = imageProcessingService.generateThumbnail(getInputStreamSafe(newFile), newFile.getContentType());
            if (thumbStream != null) {
                newThumbnailKey = baseKey + "_thumb.jpg";
                try {
                    uploadToObjectStorage(newThumbnailKey, "image/jpeg", thumbStream, thumbStream.available());
                } catch (IOException e) {
                    log.warn("Could not determine available bytes for thumbnail, continuing without it.", e);
                    newThumbnailKey = null;
                }
            }
        }

        // 4. Update the primary Document record to point to the new files
        currentDocument.setStorageKey(newStorageKey);
        currentDocument.setThumbnailStorageKey(newThumbnailKey);
        currentDocument.setUploadedBy(uploader);
        currentDocument.setUploadedAt(Instant.now());
        currentDocument.setCurrentVersionNumber(currentDocument.getCurrentVersionNumber() + 1);

        // FILE-VER-003: Reset transparency status where applicable
        // TODO (Day 24): When Scholarship transparency status is implemented, reset it to PENDING here.
        // currentDocument.setTransparencyStatus(TransparencyStatus.PENDING);

        log.info("Document {} replaced successfully. New version is {}", documentId, currentDocument.getCurrentVersionNumber());
        return documentRepository.save(currentDocument);
    }

    /**
     * Soft-deletes a document (FR-DOC-006, DB-RET-002).
     */
    @Transactional
    public void archiveDocument(UUID documentId) {
        Document document = documentRepository.findById(documentId)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found"));

        if (!document.isArchived()) {
            document.setArchivedAt(Instant.now());
            documentRepository.save(document);
            log.info("Document {} archived successfully.", documentId);
        }
    }

    // Utility methods mirroring DocumentStorageService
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