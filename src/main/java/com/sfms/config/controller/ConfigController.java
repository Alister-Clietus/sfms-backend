package com.sfms.config.controller;


import com.sfms.common.exception.ResourceNotFoundException;
import com.sfms.common.response.ApiResponse;
import com.sfms.config.dto.ConfigParameterRequest;
import com.sfms.config.dto.ConfigParameterResponse;
import com.sfms.config.entity.ConfigParameter;
import com.sfms.config.entity.ConfigParameterKey;
import com.sfms.config.service.imp.ConfigurationServiceImpl;
import com.sfms.iam.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/config/parameters")
@RequiredArgsConstructor
@Tag(name = "Admin Configuration", description = "Endpoints for managing time-versioned system configurations")
@SecurityRequirement(name = "cookieAuth")
public class ConfigController {

    private final ConfigurationServiceImpl configurationService;

    @Operation(summary = "Set a new time-versioned configuration parameter")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping
    public ResponseEntity<ApiResponse<ConfigParameterResponse>> setParameter(
            @Valid @RequestBody ConfigParameterRequest request,
            @AuthenticationPrincipal UserPrincipal currentUser) {

        ConfigParameter savedConfig = configurationService.setParameter(
                request.key(),
                request.value(),
                request.effectiveFrom(),
                currentUser.getId()
        );

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(mapToResponse(savedConfig), "Configuration parameter saved successfully"));
    }

    @Operation(summary = "Get full history of all configuration parameters")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping
    public ResponseEntity<ApiResponse<List<ConfigParameterResponse>>> getAllParameters() {
        List<ConfigParameterResponse> history = configurationService.getAllParametersHistory().stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());

        return ResponseEntity.ok(ApiResponse.success(history));
    }

    @Operation(summary = "Resolve the legally effective value for a given key as of a specific date")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/{key}/effective")
    public ResponseEntity<ApiResponse<BigDecimal>> getEffectiveValue(
            @PathVariable ConfigParameterKey key,
            @Parameter(description = "Target date (YYYY-MM-DD). Defaults to today if not provided.")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {

        LocalDate targetDate = (date != null) ? date : LocalDate.now();

        BigDecimal effectiveValue = configurationService.getParameterValueAsOfDate(key, targetDate)
                .orElseThrow(() -> new ResourceNotFoundException("No effective configuration found for the specified date"));

        return ResponseEntity.ok(ApiResponse.success(effectiveValue, "Effective value resolved for " + targetDate));
    }

    private ConfigParameterResponse mapToResponse(ConfigParameter entity) {
        return ConfigParameterResponse.builder()
                .id(entity.getId())
                .parameterKey(entity.getParameterKey())
                .value(entity.getValue())
                .effectiveFrom(entity.getEffectiveFrom())
                .setByEmail(entity.getSetBy() != null ? entity.getSetBy().getEmail() : "System")
                .setAt(entity.getSetAt())
                .build();
    }
}