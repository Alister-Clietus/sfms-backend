package com.sfms.config.repository;

import com.sfms.config.entity.ConfigParameter;
import com.sfms.config.entity.ConfigParameterKey;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ConfigParameterRepository extends JpaRepository<ConfigParameter, UUID> {

    boolean existsByParameterKeyAndEffectiveFrom(ConfigParameterKey parameterKey, LocalDate effectiveFrom);

    Optional<ConfigParameter> findTopByParameterKeyAndEffectiveFromLessThanEqualOrderByEffectiveFromDesc(
            ConfigParameterKey parameterKey,
            LocalDate targetDate
    );

    // Added for Day 5 BR-002 validation
    Optional<ConfigParameter> findTopByParameterKeyOrderByEffectiveFromDesc(ConfigParameterKey parameterKey);

    // Added for Day 5 Admin UI history view
    List<ConfigParameter> findAllByOrderByParameterKeyAscEffectiveFromDesc();
}
