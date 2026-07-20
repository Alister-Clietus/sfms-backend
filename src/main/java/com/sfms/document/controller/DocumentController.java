package com.sfms.document.controller;


import com.sfms.common.exception.ResourceNotFoundException;
import com.sfms.common.response.ApiResponse;
import com.sfms.document.dto.DocumentDownloadDto;
import com.sfms.document.dto.DocumentVersionResponse;
import com.sfms.document.entity.Document;
import com.sfms.document.repository.DocumentRepository;
import com.sfms.document.repository.DocumentVersionRepository;
import com.sfms.document.service.DocumentAccessControlService;
import com.sfms.document.service.DocumentRetrievalService;
import com.sfms.document.service.DocumentVersioningService;
import com.sfms.iam.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/documents")
@RequiredArgsConstructor
@Tag(name = "Document Management", description = "Endpoints for retrieving, versioning, and archiving documents")
@SecurityRequirement(name = "cookieAuth")
public class DocumentController {

    private final DocumentRetrievalService documentRetrievalService;
    private final DocumentVersioningService documentVersioningService;
    private final DocumentAccessControlService documentAccessControlService;
    private final DocumentRepository documentRepository;
    private final DocumentVersionRepository documentVersionRepository;

    @Operation(summary = "Download a document or its thumbnail")
    @GetMapping("/{id}")
    public ResponseEntity<byte[]> downloadDocument(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "false") boolean thumbnail,
            @AuthenticationPrincipal UserPrincipal currentUser) {

        // SEC-012: The retrieval service internally enforces DocumentAccessControlService.
        // Unauthorized requests will throw ResourceNotFoundException (404).
        DocumentDownloadDto downloadDto = documentRetrievalService.downloadDocument(id, thumbnail, currentUser);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + downloadDto.filename() + "\"")
                .contentType(MediaType.parseMediaType(downloadDto.contentType()))
                .body(downloadDto.data());
    }

    @Operation(summary = "Replace a document with a new version (FILE-VER-001)")
    @PreAuthorize("hasAnyRole('CONTRIBUTOR', 'ADMIN', 'COMMITTEE_OFFICER')")
    @PutMapping(value = "/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<Void>> replaceDocument(
            @PathVariable UUID id,
            @Parameter(description = "New file to upload") @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal UserPrincipal currentUser) {

        // 1. Fetch document and enforce authorization to modify
        Document document = documentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found"));

        documentAccessControlService.enforceAccess(document, currentUser);

        // 2. Perform replacement
        documentVersioningService.replaceDocument(id, file, currentUser.getId());

        return ResponseEntity.ok(ApiResponse.success(null, "Document successfully replaced. Previous version archived."));
    }

    @Operation(summary = "Get version history for a document")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMMITTEE_OFFICER')")
    @GetMapping("/{id}/versions")
    public ResponseEntity<ApiResponse<List<DocumentVersionResponse>>> getDocumentVersions(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal currentUser) {

        Document document = documentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found"));

        // Mandatory access gate
        documentAccessControlService.enforceAccess(document, currentUser);

        List<DocumentVersionResponse> versions = documentVersionRepository.findAllByDocumentIdOrderByVersionNumberDesc(id)
                .stream()
                .map(v -> DocumentVersionResponse.builder()
                        .id(v.getId())
                        .documentId(v.getDocument().getId())
                        .versionNumber(v.getVersionNumber())
                        .uploadedById(v.getUploadedBy().getId())
                        .uploadedByDisplayName(v.getUploadedBy().getDisplayName())
                        .uploadedAt(v.getUploadedAt())
                        .build())
                .collect(Collectors.toList());

        return ResponseEntity.ok(ApiResponse.success(versions));
    }

    @Operation(summary = "Download a specific historical version of a document")
    @PreAuthorize("hasAnyRole('ADMIN', 'COMMITTEE_OFFICER')")
    @GetMapping("/versions/{versionId}")
    public ResponseEntity<byte[]> downloadDocumentVersion(
            @PathVariable UUID versionId,
            @RequestParam(defaultValue = "false") boolean thumbnail,
            @AuthenticationPrincipal UserPrincipal currentUser) {

        // Authorization checks happen inside the retrieval service based on the parent document context
        DocumentDownloadDto downloadDto = documentRetrievalService.downloadDocumentVersion(versionId, thumbnail, currentUser);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + downloadDto.filename() + "\"")
                .contentType(MediaType.parseMediaType(downloadDto.contentType()))
                .body(downloadDto.data());
    }

    @Operation(summary = "Archive (soft-delete) a document (FR-DOC-006)")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/{id}/archive")
    public ResponseEntity<ApiResponse<Void>> archiveDocument(@PathVariable UUID id) {

        documentVersioningService.archiveDocument(id);

        return ResponseEntity.ok(ApiResponse.success(null, "Document archived successfully."));
    }
}