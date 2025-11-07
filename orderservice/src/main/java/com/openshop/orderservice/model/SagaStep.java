package com.openshop.orderservice.model;

import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Embeddable
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SagaStep {
    private String stepName;
    private String status;
    private LocalDateTime timestamp;
    private String details;
}
