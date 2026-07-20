package com.sfms.document.service;


import com.sfms.common.exception.ResourceNotFoundException;
import com.sfms.document.dto.DocumentDownloadDto;
import com.sfms.document.entity.Document;
import com.sfms.document.entity.DocumentVersion;
import com.sfms.document.repository.DocumentRepository;
import com.sfms.document.repository.DocumentVersionRepository;
import com.sfms.iam.security.UserPrincipal;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;

@Service
@RequiredArgsConstructor
public class DocumentRetrievalService {

    private static final Logger log = LoggerFactory.getLogger(DocumentRetrievalService.class);

    private final DocumentRepository documentRepository;
    private final DocumentVersionRepository documentVersionRepository;
    private final DocumentAccessControlService accessControlService;
    private final S3Client s3Client;

    @Value("${cloud.aws.s3.bucket:sfms-documents-local}")
    private String bucketName;

    /**
     * Downloads the current, active version of a Document.
     */
    @Transactional(readOnly = true)
    public DocumentDownloadDto downloadDocument(UUID documentId, boolean requestThumbnail, UserPrincipal currentUser) {
        Document document = documentRepository.findById(documentId)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found"));

        // MANDATORY SECURITY GATE
        accessControlService.enforceAccess(document, currentUser);

        String targetKey = requestThumbnail && document.getThumbnailStorageKey() != null
                ? document.getThumbnailStorageKey()
                : document.getStorageKey();

        return fetchFromStorage(targetKey, document.getDocumentType().name());
    }

    /**
     * Downloads a specific historical version of a Document (FILE-VER-002).
     */
    @Transactional(readOnly = true)
    public DocumentDownloadDto downloadDocumentVersion(UUID versionId, boolean requestThumbnail, UserPrincipal currentUser) {
        DocumentVersion version = documentVersionRepository.findById(versionId)
                .orElseThrow(() -> new ResourceNotFoundException("Document version not found"));

        // MANDATORY SECURITY GATE (Evaluated against the parent Document's context)
        accessControlService.enforceAccess(version.getDocument(), currentUser);

        String targetKey = requestThumbnail && version.getThumbnailStorageKey() != null
                ? version.getThumbnailStorageKey()
                : version.getStorageKey();

        return fetchFromStorage(targetKey, version.getDocument().getDocumentType().name() + "_V" + version.getVersionNumber());
    }

    private DocumentDownloadDto fetchFromStorage(String storageKey, String baseFilename) {
        try {
            GetObjectRequest getObjectRequest = GetObjectRequest.builder()
                    .bucket(bucketName)
                    .key(storageKey)
                    .build();

            ResponseBytes<GetObjectResponse> objectBytes = s3Client.getObjectAsBytes(getObjectRequest);
            byte[] data = objectBytes.asByteArray();
            String contentType = objectBytes.response().contentType();

            // Extract extension safely
            String extension = storageKey.contains(".") ? storageKey.substring(storageKey.lastIndexOf(".")) : "";
            String filename = baseFilename + extension;

            return DocumentDownloadDto.builder()
                    .data(data)
                    .contentType(contentType)
                    .filename(filename)
                    .build();

        } catch (Exception e) {
            log.error("S3 GetObject failed for key: {}", storageKey, e);
            throw new ResourceNotFoundException("File payload could not be retrieved from storage.");
        }
    }
}
