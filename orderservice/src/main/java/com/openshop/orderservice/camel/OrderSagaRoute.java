package com.openshop.orderservice.camel;

import com.openshop.orderservice.camel.processor.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.camel.builder.RouteBuilder;
import org.apache.camel.model.SagaPropagation;
import org.springframework.stereotype.Component;

/**
 * Apache Camel Saga Route for Order Processing
 * This replaces the OrderSagaOrchestrator with a declarative Camel Saga pattern
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderSagaRoute extends RouteBuilder {

    private final SagaInitProcessor sagaInitProcessor;
    private final OrderCreationProcessor orderCreationProcessor;
    private final PaymentProcessor paymentProcessor;
    private final InventoryProcessor inventoryProcessor;
    private final OrderCompletionProcessor orderCompletionProcessor;
    private final PaymentCompensationProcessor paymentCompensationProcessor;
    private final InventoryCompensationProcessor inventoryCompensationProcessor;

    @Override
    public void configure() throws Exception {
        
        // Configure error handling
        errorHandler(defaultErrorHandler()
                .maximumRedeliveries(0)
                .logStackTrace(true));

        // ==========================================
        // MAIN SAGA ROUTE: Order Placement
        // ==========================================
        from("direct:placeOrderSaga")
                .routeId("order-saga-main")
                .log("Starting Order Saga for orderId: ${header.orderId}")
                
                // Initialize saga execution tracking
                .bean(sagaInitProcessor)
                
                // Start saga with compensation
                .saga()
                    .propagation(SagaPropagation.REQUIRES_NEW)
                    .option("orderId", header("orderId"))
                    .option("userId", header("userId"))
                    .compensation("direct:compensateFullOrder")
                
                // Step 1: Create order in database
                .log("Step 1: Creating order")
                .bean(orderCreationProcessor)
                
                // Step 2: Process payment
                .log("Step 2: Processing payment")
                .to("direct:processPayment")
                
                // Step 3: Reserve inventory for all items
                .log("Step 3: Reserving inventory")
                .to("direct:reserveInventory")
                
                // Step 4: Complete order
                .log("Step 4: Completing order")
                .bean(orderCompletionProcessor)
                
                .log("Order Saga completed successfully for orderId: ${header.orderId}");

        // ==========================================
        // SUB-ROUTE: Payment Processing
        // ==========================================
        from("direct:processPayment")
                .routeId("saga-payment-step")
                .saga()
                    .propagation(SagaPropagation.MANDATORY)
                    .compensation("direct:compensatePayment")
                
                .log("Initiating payment for orderId: ${header.orderId}")
                .bean(paymentProcessor)
                .choice()
                    .when(simple("${header.paymentSuccess} == false"))
                        .log("Payment failed for orderId: ${header.orderId}")
                        .throwException(new RuntimeException("Payment failed"))
                    .otherwise()
                        .log("Payment successful for orderId: ${header.orderId}")
                .end();

        // ==========================================
        // SUB-ROUTE: Inventory Reservation
        // ==========================================
        from("direct:reserveInventory")
                .routeId("saga-inventory-step")
                .saga()
                    .propagation(SagaPropagation.MANDATORY)
                    .compensation("direct:compensateInventory")
                
                .log("Reserving inventory for orderId: ${header.orderId}")
                .bean(inventoryProcessor)
                .choice()
                    .when(simple("${header.inventorySuccess} == false"))
                        .log("Inventory reservation failed for orderId: ${header.orderId}")
                        .throwException(new RuntimeException("Inventory reservation failed"))
                    .otherwise()
                        .log("Inventory reservation successful for orderId: ${header.orderId}")
                .end();

        // ==========================================
        // COMPENSATION ROUTES
        // ==========================================
        
        // Full order compensation (triggered at saga level)
        from("direct:compensateFullOrder")
                .routeId("saga-full-compensation")
                .log("Starting full compensation for orderId: ${header.orderId}")
                .bean(paymentCompensationProcessor)
                .bean(inventoryCompensationProcessor)
                .log("Full compensation completed for orderId: ${header.orderId}");

        // Payment compensation (triggered at payment step level)
        from("direct:compensatePayment")
                .routeId("saga-payment-compensation")
                .log("Compensating payment for orderId: ${header.orderId}")
                .bean(paymentCompensationProcessor)
                .log("Payment compensation completed for orderId: ${header.orderId}");

        // Inventory compensation (triggered at inventory step level)
        from("direct:compensateInventory")
                .routeId("saga-inventory-compensation")
                .log("Compensating inventory for orderId: ${header.orderId}")
                .bean(inventoryCompensationProcessor)
                .log("Inventory compensation completed for orderId: ${header.orderId}");
                
        // ==========================================
        // EXTERNAL COMPENSATION TRIGGER
        // (Called by payment service when payment fails)
        // ==========================================
        from("direct:triggerCompensation")
                .routeId("saga-external-compensation-trigger")
                .log("External compensation triggered for orderId: ${header.orderId}")
                // Transfer saga from header to exchange property for processor access
                .process(exchange -> {
                    Object saga = exchange.getIn().getHeader("sagaExecution");
                    if (saga != null) {
                        exchange.setProperty("sagaExecution", saga);
                    }
                })
                .bean(inventoryCompensationProcessor)
                .log("External compensation completed for orderId: ${header.orderId}");
    }
}
