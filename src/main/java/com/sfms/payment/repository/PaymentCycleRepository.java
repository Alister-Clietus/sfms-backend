package com.sfms.payment.repository;


import com.sfms.payment.entity.PaymentCycle;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface PaymentCycleRepository extends JpaRepository<PaymentCycle, UUID> {

    Optional<PaymentCycle> findByStartDateAndEndDate(LocalDate startDate, LocalDate endDate);

    @Query("SELECT p FROM PaymentCycle p WHERE :targetDate >= p.startDate AND :targetDate <= p.endDate")
    Optional<PaymentCycle> findCycleContainingDate(@Param("targetDate") LocalDate targetDate);
}
