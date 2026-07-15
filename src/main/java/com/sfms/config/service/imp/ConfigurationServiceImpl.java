package com.sfms.config.service.imp;



import com.sfms.audit.service.AuditLogStubService;
import com.sfms.common.exception.ConfigParameterConflictException;
import com.sfms.common.exception.ResourceNotFoundException;
import com.sfms.config.entity.ConfigParameter;
import com.sfms.config.entity.ConfigParameterKey;
import com.sfms.config.repository.ConfigParameterRepository;
import com.sfms.config.service.ConfigurationService;
import com.sfms.config.service.EffectiveDateResolver;
import com.sfms.iam.entity.User;
import com.sfms.iam.repository.UserRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ConfigurationServiceImpl implements ConfigurationService {

    private static final Logger log = LoggerFactory.getLogger(ConfigurationServiceImpl.class);

    private final ConfigParameterRepository configParameterRepository;
    private final EffectiveDateResolver effectiveDateResolver;
    private final UserRepository userRepository;
    private final AuditLogStubService auditLogStubService;

    @Override
    @Transactional
    public ConfigParameter setParameter(ConfigParameterKey key, BigDecimal value, LocalDate effectiveFrom, UUID setByUserId) {
        log.info("Attempting to set configuration parameter: {} = {} effective from {}", key, value, effectiveFrom);

        // BR-002 Validation 1: Exact date collision
        if (configParameterRepository.existsByParameterKeyAndEffectiveFrom(key, effectiveFrom)) {
            throw new ConfigParameterConflictException("A configuration parameter for this key and exact effective date already exists.");
        }

        // BR-002 Validation 2: No retroactive timeline manipulation
        Optional<ConfigParameter> latest = configParameterRepository.findTopByParameterKeyOrderByEffectiveFromDesc(key);
        if (latest.isPresent() && effectiveFrom.isBefore(latest.get().getEffectiveFrom())) {
            throw new ConfigParameterConflictException(
                    String.format("Cannot set an effective date (%s) earlier than the currently latest defined entry (%s).",
                            effectiveFrom, latest.get().getEffectiveFrom())
            );
        }

        User adminUser = userRepository.findById(setByUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Admin user not found"));

        ConfigParameter newConfig = ConfigParameter.builder()
                .parameterKey(key)
                .value(value)
                .effectiveFrom(effectiveFrom)
                .setBy(adminUser)
                .build();

        ConfigParameter savedConfig = configParameterRepository.save(newConfig);

        // AUDIT-IMPL-001 (Early Stub): Record the configuration change
        Map<String, Object> auditPayload = Map.of(
                "key", key.name(),
                "new_value", value,
                "effective_from", effectiveFrom.toString()
        );
        auditLogStubService.logEvent("CREATE_CONFIG", "ConfigParameter", savedConfig.getId().toString(), auditPayload, adminUser);

        return savedConfig;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<BigDecimal> getActiveParameterValue(ConfigParameterKey key) {
        return getParameterValueAsOfDate(key, LocalDate.now());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<BigDecimal> getParameterValueAsOfDate(ConfigParameterKey key, LocalDate targetDate) {
        // Delegates to the algorithmic resolver
        try {
            return Optional.of(effectiveDateResolver.resolveValue(key, targetDate));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    @Transactional(readOnly = true)
    public List<ConfigParameter> getAllParametersHistory() {
        return configParameterRepository.findAllByOrderByParameterKeyAscEffectiveFromDesc();
    }
}