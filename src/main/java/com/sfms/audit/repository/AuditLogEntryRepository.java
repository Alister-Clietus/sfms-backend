package com.sfms.audit.repository;


import com.sfms.audit.entity.AuditLogEntry;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface AuditLogEntryRepository extends JpaRepository<AuditLogEntry, UUID> {
    // Basic write repository for Day 5; read patterns will be added in Day 17.
}