package com.sfms.iam.repository;

import java.time.Instant;

import com.sfms.iam.entity.TokenBlocklist;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface TokenBlocklistRepository extends JpaRepository<TokenBlocklist, String> {

    @Modifying
    @Query("DELETE FROM TokenBlocklist t WHERE t.expiresAt < :now")
    void deleteExpiredTokens(@Param("now") Instant now);
}