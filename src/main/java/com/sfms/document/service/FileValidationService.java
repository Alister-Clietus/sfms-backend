package com.sfms.document.service;

import com.sfms.common.exception.InvalidFileException;
import com.sfms.document.entity.DocumentType;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import org.apache.tika.Tika;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class FileValidationService {

    private static final Logger log = LoggerFactory.getLogger(FileValidationService.class);
    private static final long MAX_FILE_SIZE_BYTES = 5 * 1024 * 1024; // 5 MB

    // Full MIME allow-list per document type (Section 25.2)
    private static final Map<DocumentType, List<String>> ALLOWED_MIME_MAP = Map.of(
            DocumentType.PAYMENT_SCREENSHOT, List.of("image/jpeg", "image/png"),
            DocumentType.PASSBOOK_COPY, List.of("image/jpeg", "image/png", "application/pdf"),
            DocumentType.STUDENT_SCHOLARSHIP_FORM, List.of("application/pdf"),
            DocumentType.COLLEGE_ACK_RECEIPT, List.of("application/pdf", "image/jpeg", "image/png"),
            DocumentType.OTHER_SUPPORTING_DOC, List.of("application/pdf", "image/jpeg", "image/png")
    );

    private final Tika tika;

    public FileValidationService() {
        this.tika = new Tika();
    }

    public void validateFile(MultipartFile file, DocumentType documentType) {
        if (file == null || file.isEmpty()) {
            throw new InvalidFileException("File cannot be null or empty.");
        }

        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            log.warn("File size validation failed: {} bytes", file.getSize());
            throw new InvalidFileException("File exceeds maximum allowed size of 5MB.");
        }

        List<String> allowedMimes = ALLOWED_MIME_MAP.getOrDefault(documentType, List.of());
        String declaredMimeType = file.getContentType();

        if (declaredMimeType == null || !allowedMimes.contains(declaredMimeType.toLowerCase())) {
            log.warn("Declared MIME type rejected: {} for doc type: {}", declaredMimeType, documentType);
            throw new InvalidFileException("Invalid file type for " + documentType + ". Allowed: " + allowedMimes);
        }

        try (InputStream inputStream = file.getInputStream()) {
            String sniffedMimeType = tika.detect(inputStream);
            log.debug("Tika sniffed MIME type: {}", sniffedMimeType);

            if (!allowedMimes.contains(sniffedMimeType.toLowerCase())) {
                log.warn("SECURITY ALERT: Sniffed MIME type {} does not match allowed types for {}", sniffedMimeType, documentType);
                throw new InvalidFileException("File content does not match allowed file types. Upload rejected.");
            }
        } catch (IOException e) {
            log.error("Failed to read file content for sniffing", e);
            throw new InvalidFileException("Could not validate file content.");
        }
    }
}