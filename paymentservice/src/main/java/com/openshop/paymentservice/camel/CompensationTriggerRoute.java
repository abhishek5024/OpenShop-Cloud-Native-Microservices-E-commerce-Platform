package com.openshop.paymentservice.camel;

import lombok.extern.slf4j.Slf4j;
import org.apache.camel.Exchange;
import org.apache.camel.LoggingLevel;
import org.apache.camel.builder.RouteBuilder;
import org.springframework.stereotype.Component;

/**
 * Apache Camel Route for triggering compensation in Order Service
 * This route handles the callback from Payment Service to Order Service
 * when a payment fails and inventory needs to be rolled back
 */
@Slf4j
@Component
public class CompensationTriggerRoute extends RouteBuilder {

    @org.springframework.beans.factory.annotation.Value("${order.service.url:http://order-service:8083}")
    private String orderServiceUrl;

    @Override
    public void configure() throws Exception {
        
        final String ORDER_SERVICE_COMPENSATE_URL = orderServiceUrl + "/api/orders/compensate";
        
        // Configure error handling with retry logic
        errorHandler(defaultErrorHandler()
                .maximumRedeliveries(3)
                .redeliveryDelay(2000)  // 2 seconds between retries
                .retryAttemptedLogLevel(LoggingLevel.WARN)
                .logStackTrace(true)
                .logExhausted(true));

        // ==========================================
        // ERROR HANDLING - MUST BE DEFINED FIRST
        // ==========================================
        onException(Exception.class)
                .handled(true)
                .log(LoggingLevel.ERROR, 
                    "CRITICAL: Failed to trigger compensation for order: ${header.orderId} after ${header.CamelRedeliveryCounter} retries")
                .log(LoggingLevel.ERROR, "Exception: ${exception.message}")
                
                // Send to dead letter queue for manual intervention
                .to("direct:compensationFailureQueue")
                
                // Set error response
                .setBody(simple("Compensation trigger failed for order: ${header.orderId}"));

        // ==========================================
        // COMPENSATION TRIGGER ROUTE
        // ==========================================
        from("direct:triggerCompensation")
                .routeId("payment-compensation-trigger")
                .log(LoggingLevel.INFO, "Triggering compensation for order: ${header.orderId}")
                
                // Build compensation URL with order ID
                .setHeader("compensationUrl", simple(ORDER_SERVICE_COMPENSATE_URL + "/${header.orderId}"))
                
                // Set HTTP headers
                .setHeader(Exchange.HTTP_METHOD, constant("POST"))
                .setHeader("X-User-Id", simple("${header.userId}"))
                .setHeader("X-Correlation-ID", simple("${header.orderId}"))
                .setHeader("X-Compensation-Trigger", constant("PAYMENT_FAILURE"))
                .setHeader("Content-Type", constant("application/json"))
                
                // Log request details
                .log(LoggingLevel.DEBUG, "Sending compensation request to: ${header.compensationUrl}")
                
                // Make HTTP call to Order Service
                .toD("${header.compensationUrl}?bridgeEndpoint=true&throwExceptionOnFailure=true")
                
                .log(LoggingLevel.INFO, "Compensation triggered successfully for order: ${header.orderId}")
                .log(LoggingLevel.DEBUG, "Response from Order Service: ${body}");

        // ==========================================
        // DEAD LETTER QUEUE
        // ==========================================
        from("direct:compensationFailureQueue")
                .routeId("compensation-failure-dlq")
                .log(LoggingLevel.ERROR, 
                    "Adding failed compensation to DLQ - Order: ${header.orderId}, User: ${header.userId}")
                
                // In production, this could:
                // - Store in database for manual processing
                // - Send to monitoring system
                // - Trigger alerts
                // - Write to file system
                .to("log:compensation-failures?level=ERROR&showAll=true");
    }
}
