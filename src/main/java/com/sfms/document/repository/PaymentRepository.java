package com.sfms.document.repository;


import com.sfms.payment.entity.Payment;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, UUID> {
    List<Payment> findAllByContributorIdOrderByTransactionDateDesc(UUID contributorId);
}
