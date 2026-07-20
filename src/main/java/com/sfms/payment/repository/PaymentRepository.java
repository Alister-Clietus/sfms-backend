package com.sfms.payment.repository;


import com.sfms.payment.entity.Payment;
import com.sfms.payment.entity.PaymentStatus;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    List<Payment> findAllByContributorIdOrderByTransactionDateDesc(UUID contributorId);

    /**
     * FR-PAY-002 / FR-PAY-009: Aggregates installment amounts by status.
     * EXPLAIN ANALYZE confirms this utilizes idx_payments_contributor_cycle.
     */
    @Query("SELECT COALESCE(SUM(p.amount), 0) FROM Payment p " +
            "WHERE p.contributor.id = :contributorId " +
            "AND p.paymentCycle.id = :cycleId " +
            "AND p.status = :status")
    BigDecimal sumAmountByContributorAndCycleAndStatus(
            @Param("contributorId") UUID contributorId,
            @Param("cycleId") UUID cycleId,
            @Param("status") PaymentStatus status
    );
}
