package com.sfms.payment.service.ocr;

import static org.junit.jupiter.api.Assertions.*;

import com.sfms.payment.dto.OcrExtractionResponse;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class OcrExtractionServiceTest {

    private OcrExtractionService ocrService;

    @BeforeEach
    void setUp() {
        ocrService = new OcrExtractionService();
    }

    @Test
    void extractPaymentDetails_SuccessfulSimulation_ParsesRegexCorrectly() {
        MockMultipartFile dummyFile = new MockMultipartFile("screenshot", "receipt.png", "image/png", new byte[]{1,2,3});

        OcrExtractionResponse response = ocrService.extractPaymentDetails(dummyFile);

        assertTrue(response.extractionSuccessful());
        assertEquals("UTR9876543210", response.suggestedTransactionId());
        assertEquals(0, new BigDecimal("1500.00").compareTo(response.suggestedAmount()));
        assertEquals(LocalDate.of(2025, 11, 15), response.suggestedDate());
        assertEquals("Data extracted successfully. Please verify.", response.message());
    }

    @Test
    void extractPaymentDetails_OcrFailure_ProvidesGracefulFallback() {
        // Passing null causes the simulateCloudOcrCall to throw a NullPointerException
        // This validates our outer try-catch block provides a soft UI fallback rather than a 500 error.
        OcrExtractionResponse response = ocrService.extractPaymentDetails(null);

        assertFalse(response.extractionSuccessful());
        assertNull(response.suggestedTransactionId());
        assertNull(response.suggestedAmount());
        assertEquals("Auto-extraction unavailable. Please enter details manually.", response.message());
    }
}