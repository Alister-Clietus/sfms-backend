package com.sfms.document.dto;

import lombok.Builder;

@Builder
public record DocumentDownloadDto(
        byte[] data,
        String contentType,
        String filename
) {}