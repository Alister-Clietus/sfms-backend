package com.sfms.audit.service;


import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sfms.audit.entity.AuditLogEntry;
import com.sfms.audit.repository.AuditLogEntryRepository;
import com.sfms.iam.entity.User;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuditLogStubService {

    private static final Logger log = LoggerFactory.getLogger(AuditLogStubService.class);
    private final AuditLogEntryRepository auditLogEntryRepository;
    private final ObjectMapper objectMapper;

    /**
     * Records an audit event.
     * Uses REQUIRES_NEW to ensure the audit log is written even if the parent transaction
     * has subsequent non-fatal issues, maintaining a strict trail of attempt intents.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logEvent(String actionType, String entityName, String entityId, Map<String, Object> changes, User performedBy) {
        try {
            String payloadJson = objectMapper.writeValueAsString(changes);

            AuditLogEntry entry = AuditLogEntry.builder()
                    .actionType(actionType)
                    .entityName(entityName)
                    .entityId(entityId)
                    .changesPayload(payloadJson)
                    .performedBy(performedBy)
                    .build();

            auditLogEntryRepository.save(entry);
            log.debug("Audit log recorded: {} on {} [{}]", actionType, entityName, entityId);

        } catch (JsonProcessingException e) {
            // We log the error but do not disrupt the business transaction for a serialization failure in the stub.
            log.error("Failed to serialize audit payload for {} action on {}", actionType, entityName, e);
        }
    }
}