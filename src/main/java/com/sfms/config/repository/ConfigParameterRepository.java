package com.sfms.config.repository;


import com.sfms.config.entity.ConfigParameter;
import com.sfms.config.entity.ConfigParameterKey;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ConfigParameterRepository extends JpaRepository<ConfigParameter, UUID> {

    // DB-PRIN-007, BR-002 programmatic guard
    boolean existsByParameterKeyAndEffectiveFrom(ConfigParameterKey parameterKey, LocalDate effectiveFrom);

    // Fetches the most recent configuration applicable for a given date
    Optional<ConfigParameter> findTopByParameterKeyAndEffectiveFromLessThanEqualOrderByEffectiveFromDesc(
            ConfigParameterKey parameterKey,
            LocalDate targetDate
    );
}
