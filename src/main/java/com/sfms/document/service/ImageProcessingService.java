package com.sfms.document.service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import net.coobird.thumbnailator.Thumbnails;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class ImageProcessingService {

    private static final Logger log = LoggerFactory.getLogger(ImageProcessingService.class);
    private static final int THUMBNAIL_MAX_WIDTH = 400;
    private static final int THUMBNAIL_MAX_HEIGHT = 400;
    private static final double THUMBNAIL_QUALITY = 0.7;

    /**
     * Generates a compressed thumbnail for image files.
     * Returns null if the file is not a supported image (e.g., PDF).
     */
    public InputStream generateThumbnail(InputStream originalFileStream, String mimeType) {
        if (!isImageMimeType(mimeType)) {
            return null; // Skip thumbnail generation for non-images
        }

        try {
            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            Thumbnails.of(originalFileStream)
                    .size(THUMBNAIL_MAX_WIDTH, THUMBNAIL_MAX_HEIGHT)
                    .outputQuality(THUMBNAIL_QUALITY)
                    .outputFormat("jpg") // Standardize thumbnails to JPG
                    .toOutputStream(outputStream);

            log.debug("Thumbnail generated successfully. Mime: {}", mimeType);
            return new ByteArrayInputStream(outputStream.toByteArray());
        } catch (Exception e) {
            log.error("Failed to generate thumbnail. Proceeding without it.", e);
            return null;
        }
    }

    public boolean isImageMimeType(String mimeType) {
        return mimeType != null && mimeType.toLowerCase().startsWith("image/");
    }
}