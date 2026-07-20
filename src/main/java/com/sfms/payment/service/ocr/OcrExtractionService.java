package com.sfms.payment.service.ocr;

import com.sfms.payment.dto.OcrExtractionResponse;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class OcrExtractionService {

    private static final Logger log = LoggerFactory.getLogger(OcrExtractionService.class);

    // Regex patterns for Indian banking transaction IDs and standard currency formats
    private static final Pattern UTR_PATTERN = Pattern.compile("\\b(?:UTR|Ref|Txn|IMPS)[\\s\\-:]*([A-Z0-9]{10,22})\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern AMOUNT_PATTERN = Pattern.compile("\\b(?:Rs\\.?|INR|₹)\\s*([0-9]{1,7}(?:,[0-9]{2,3})*(?:\\.[0-9]{2})?)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern DATE_PATTERN = Pattern.compile("\\b([0-9]{2}[-/][0-9]{2}[-/][0-9]{2,4})\\b");

    /**
     * Extracts text from the payment screenshot and attempts to parse key fields.
     * Implements a graceful fallback (FR-PAY-005): If OCR fails, returns a partial/failed
     * response rather than throwing, forcing the user into manual entry (UC-01 Alternate Flow A1).
     *
     * @param file The uploaded screenshot file.
     * @return OcrExtractionResponse with suggested fields.
     */
    public OcrExtractionResponse extractPaymentDetails(MultipartFile file) {
        log.info("Initiating OCR extraction for file: {}", file.getOriginalFilename());

        try {
            // In a production environment, this delegates to AWS Textract or Tesseract.
            // For the scope of this implementation and to prevent hard dependencies on
            // cloud credentials during local dev (DEVOPS-COST-001), we simulate the text extraction
            // call. The regex parsing logic remains production-ready for the resulting string.
            String extractedRawText = simulateCloudOcrCall(file);

            return parseTextToResponse(extractedRawText);

        } catch (Exception e) {
            log.error("OCR Extraction failed entirely. Falling back to manual entry.", e);
            // Graceful degradation: Return empty suggestions with failure flag.
            return OcrExtractionResponse.builder()
                    .extractionSuccessful(false)
                    .message("Auto-extraction unavailable. Please enter details manually.")
                    .build();
        }
    }

    private OcrExtractionResponse parseTextToResponse(String text) {
        String transactionId = extractRegex(UTR_PATTERN, text);
        String amountStr = extractRegex(AMOUNT_PATTERN, text);
        String dateStr = extractRegex(DATE_PATTERN, text);

        BigDecimal amount = null;
        if (amountStr != null) {
            try {
                amount = new BigDecimal(amountStr.replace(",", ""));
            } catch (NumberFormatException ignored) {}
        }

        LocalDate date = null;
        if (dateStr != null) {
            try {
                // Simplistic parsing for demonstration (assuming DD/MM/YYYY or similar based on regex)
                // A robust implementation would use a date parser library configured for regional formats.
                String normalizedDate = dateStr.replace("/", "-");
                // Dummy fallback parse assuming standard ISO-like extraction for now
                if(normalizedDate.length() == 10) {
                    String[] parts = normalizedDate.split("-");
                    if (parts.length == 3 && parts[2].length() == 4) {
                        date = LocalDate.of(Integer.parseInt(parts[2]), Integer.parseInt(parts[1]), Integer.parseInt(parts[0]));
                    }
                }
            } catch (Exception ignored) {}
        }

        boolean hasAnyData = transactionId != null || amount != null || date != null;

        return OcrExtractionResponse.builder()
                .suggestedTransactionId(transactionId)
                .suggestedAmount(amount)
                .suggestedDate(date)
                .extractionSuccessful(hasAnyData)
                .message(hasAnyData ? "Data extracted successfully. Please verify." : "Could not confidently read data. Please enter manually.")
                .build();
    }

    private String extractRegex(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        if (matcher.find()) {
            return matcher.group(1).trim();
        }
        return null;
    }

    /**
     * Simulates the external API call (e.g., AWS Textract).
     */
    private String simulateCloudOcrCall(MultipartFile file) throws Exception {
        // Simulating network latency
        Thread.sleep(1500);

        // Simulating a successful extraction of a standard Indian bank receipt
        return "Transaction Successful\n" +
                "Ref No: UTR9876543210\n" +
                "Paid to SFMS Trust\n" +
                "Amount: ₹ 1,500.00\n" +
                "Date: 15-11-2025\n" +
                "Thank you for your contribution.";
    }
}