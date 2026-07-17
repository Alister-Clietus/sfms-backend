package com.sfms.document.service;


import com.sfms.common.exception.InvalidFileException;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import org.apache.tika.Tika;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class FileValidationService {

    private static final Logger log = LoggerFactory.getLogger(FileValidationService.class);

    // Day 7 constraints: Payment screenshots only (JPG/PNG)
    private static final List<String> ALLOWED_MIME_TYPES = List.of("image/jpeg", "image/png");
    private static final long MAX_FILE_SIZE_BYTES = 5 * 1024 * 1024; // 5 MB

    private final Tika tika;

    public FileValidationService() {
        this.tika = new Tika();
    }

    /**
     * Validates the uploaded file strictly against size, declared MIME type,
     * and actual content-sniffed MIME type (SEC-019).
     */
    public void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidFileException("File cannot be null or empty.");
        }

        // 1. Size Validation (FILE-UP-001)
        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            log.warn("File size validation failed: {} bytes", file.getSize());
            throw new InvalidFileException("File exceeds maximum allowed size of 5MB.");
        }

        // 2. Declared Content-Type Validation (FILE-UP-002)
        String declaredMimeType = file.getContentType();
        if (declaredMimeType == null || !ALLOWED_MIME_TYPES.contains(declaredMimeType.toLowerCase())) {
            log.warn("Declared MIME type rejected: {}", declaredMimeType);
            throw new InvalidFileException("Invalid file type. Only JPG and PNG are allowed.");
        }

        // 3. Deep Content Sniffing Validation (FILE-UP-003, SEC-019)
        // Defends against disguised files (e.g., malware.exe renamed to screenshot.png)
        try (InputStream inputStream = file.getInputStream()) {
            String sniffedMimeType = tika.detect(inputStream);
            log.debug("Tika sniffed MIME type: {}", sniffedMimeType);

            if (!ALLOWED_MIME_TYPES.contains(sniffedMimeType.toLowerCase())) {
                log.warn("SECURITY ALERT: Content sniffing detected a mismatched/malicious file type: {} vs declared: {}",
                        sniffedMimeType, declaredMimeType);
                throw new InvalidFileException("File content does not match allowed file types. Upload rejected.");
            }
        } catch (IOException e) {
            log.error("Failed to read file content for sniffing", e);
            throw new InvalidFileException("Could not validate file content.");
        }
    }
}