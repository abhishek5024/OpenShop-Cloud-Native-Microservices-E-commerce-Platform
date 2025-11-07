package com.openshop.orderservice.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "saga_executions")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SagaExecution {
    
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    
    private UUID orderId;
    private String sagaType; // "ORDER_PLACEMENT"
    private String currentStep; // "STARTED", "PAYMENT_INITIATED", "INVENTORY_RESERVED", etc.
    private String status; // "IN_PROGRESS", "COMPLETED", "COMPENSATING", "FAILED"
    
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "saga_execution_steps", joinColumns = @JoinColumn(name = "saga_execution_id"))
    @Builder.Default
    private List<SagaStep> completedSteps = new ArrayList<>();
    
    private LocalDateTime startedAt;
    private LocalDateTime completedAt;
    
    @Column(columnDefinition = "TEXT")
    private String errorMessage;
}
