package com.openshop.orderservice.repository;

import com.openshop.orderservice.model.SagaExecution;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface SagaExecutionRepository extends JpaRepository<SagaExecution, UUID> {
    Optional<SagaExecution> findByOrderId(UUID orderId);
}
