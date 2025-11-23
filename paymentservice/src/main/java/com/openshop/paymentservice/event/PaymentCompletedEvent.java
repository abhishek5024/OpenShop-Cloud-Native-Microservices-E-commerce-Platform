package com.openshop.paymentservice.event;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Builder
public class PaymentCompletedEvent {
    private String orderId;
    private String status; // SUCCESS / FAILURE
    private String transactionId;
}

