package com.sfms.document.dto;

import java.time.Instant;
import java.util.UUID;
import lombok.Builder;

@Builder
public record DocumentVersionResponse(
        UUID id,
        UUID documentId,
        Integer versionNumber,
        UUID uploadedById,
        String uploadedByDisplayName,
        Instant uploadedAt
) {}