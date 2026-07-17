package com.sfms.document.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import com.sfms.common.exception.InvalidFileException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

@ExtendWith(MockitoExtension.class)
class FileValidationServiceTest {

    private FileValidationService fileValidationService;

    @BeforeEach
    void setUp() {
        fileValidationService = new FileValidationService();
    }

    @Test
    void validateFile_ValidPng_PassesValidation() {
        // A minimal valid PNG magic number signature
        byte[] realPngBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        MockMultipartFile validFile = new MockMultipartFile("file", "screenshot.png", "image/png", realPngBytes);

        assertDoesNotThrow(() -> fileValidationService.validateFile(validFile));
    }

    @Test
    void validateFile_ExceedsSizeLimit_ThrowsException() {
        // 6 MB array (Limit is 5MB)
        byte[] oversizedBytes = new byte[6 * 1024 * 1024];
        MockMultipartFile largeFile = new MockMultipartFile("file", "screenshot.png", "image/png", oversizedBytes);

        InvalidFileException exception = assertThrows(InvalidFileException.class,
                () -> fileValidationService.validateFile(largeFile));
        assertEquals("File exceeds maximum allowed size of 5MB.", exception.getMessage());
    }

    @Test
    void validateFile_InvalidDeclaredMimeType_ThrowsException() {
        byte[] pdfBytes = "Dummy PDF Content".getBytes();
        MockMultipartFile pdfFile = new MockMultipartFile("file", "document.pdf", "application/pdf", pdfBytes);

        InvalidFileException exception = assertThrows(InvalidFileException.class,
                () -> fileValidationService.validateFile(pdfFile));
        assertEquals("Invalid file type. Only JPG and PNG are allowed.", exception.getMessage());
    }

    @Test
    void validateFile_SEC019_DisguisedExecutable_ThrowsException() {
        // SEC-019: Attack simulation.
        // A user uploads a plain text script but names it .png and sets the content type to image/png.
        byte[] fakeImageBytes = "echo 'This is a malicious script'".getBytes();
        MockMultipartFile disguisedFile = new MockMultipartFile("file", "malware.png", "image/png", fakeImageBytes);

        // Tika will sniff the byte stream, realize it is text/plain (not image/png), and reject it.
        InvalidFileException exception = assertThrows(InvalidFileException.class,
                () -> fileValidationService.validateFile(disguisedFile));
        assertEquals("File content does not match allowed file types. Upload rejected.", exception.getMessage());
    }
}