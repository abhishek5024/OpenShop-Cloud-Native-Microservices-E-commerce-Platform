package com.openshop.paymentservice.controller;




import com.openshop.paymentservice.model.Payment;
import com.openshop.paymentservice.service.PaymentService;
import org.springframework.web.bind.annotation.*;

import java.util.Optional;
import java.util.UUID;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/initiate")
    public Payment initiatePayment(@RequestBody Payment paymentRequest, @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        // Generate idempotency key if not provided
        if (idempotencyKey == null || idempotencyKey.isEmpty()) {
            idempotencyKey = paymentRequest.getOrderId().toString() + "-payment";
        }
        return paymentService.initiatePayment(paymentRequest, idempotencyKey);
    }

    @PostMapping("/process/{orderId}")
    public Payment processPayment(@PathVariable UUID orderId, @RequestParam boolean success) {
        if(success) {
            return paymentService.confirmPayment(orderId);
        }
        else {
            return paymentService.failPayment(orderId);
        }
    }

    @GetMapping("/{orderId}")
    public Optional<Payment> getPaymentStatus(@PathVariable UUID orderId) {
        return paymentService.getPaymentStatus(orderId);
    }

    // Compensation endpoint for Saga pattern
    @PostMapping("/cancel/{orderId}")
    public Payment cancelPayment(@PathVariable UUID orderId) {
        return paymentService.cancelPayment(orderId);
    }
}
