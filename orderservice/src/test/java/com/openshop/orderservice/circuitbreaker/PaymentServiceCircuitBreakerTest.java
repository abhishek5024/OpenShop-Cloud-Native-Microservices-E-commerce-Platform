package com.openshop.orderservice.circuitbreaker;

import com.openshop.orderservice.client.PaymentClient;
import com.openshop.orderservice.client.PaymentClientFallback;
import com.openshop.orderservice.dto.PaymentRequest;
import feign.FeignException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.TestPropertySource;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * Integration tests for Circuit Breaker pattern in Payment Service communication
 */
@SpringBootTest
@TestPropertySource(properties = {
        "resilience4j.circuitbreaker.instances.paymentService.minimumNumberOfCalls=3",
        "resilience4j.circuitbreaker.instances.paymentService.failureRateThreshold=50",
        "resilience4j.circuitbreaker.instances.paymentService.waitDurationInOpenState=10s",
        "resilience4j.circuitbreaker.instances.paymentService.slidingWindowSize=5"
})
class PaymentServiceCircuitBreakerTest {

    @MockBean
    private PaymentClient paymentClient;

    @Autowired
    private CircuitBreakerRegistry circuitBreakerRegistry;

    @Autowired
    private PaymentClientFallback paymentClientFallback;

    private CircuitBreaker circuitBreaker;

    @BeforeEach
    void setUp() {
        // Get or create the circuit breaker
        circuitBreaker = circuitBreakerRegistry.circuitBreaker("paymentService");
        
        // Reset circuit breaker state before each test
        circuitBreaker.reset();
    }

    @Test
    void testCircuitBreakerExists() {
        assertNotNull(circuitBreaker, "Circuit breaker should be registered");
        assertEquals("paymentService", circuitBreaker.getName());
        assertEquals(CircuitBreaker.State.CLOSED, circuitBreaker.getState());
    }

    @Test
    void testSuccessfulCallKeepsCircuitClosed() {
        // Arrange
        PaymentRequest request = createTestPaymentRequest();
        when(paymentClient.initiatePayment(anyString(), any(PaymentRequest.class)))
                .thenReturn(request);

        // Act - Make successful calls
        for (int i = 0; i < 5; i++) {
            circuitBreaker.executeSupplier(() -> 
                paymentClient.initiatePayment("test-key", request));
        }

        // Assert
        assertEquals(CircuitBreaker.State.CLOSED, circuitBreaker.getState());
        verify(paymentClient, times(5)).initiatePayment(anyString(), any(PaymentRequest.class));
    }

    @Test
    void testCircuitOpensAfterFailureThreshold() {
        // Arrange
        PaymentRequest request = createTestPaymentRequest();
        when(paymentClient.initiatePayment(anyString(), any(PaymentRequest.class)))
                .thenThrow(FeignException.ServiceUnavailable.class);

        // Act - Make failing calls to trip the circuit breaker
        for (int i = 0; i < 5; i++) {
            try {
                circuitBreaker.executeSupplier(() -> 
                    paymentClient.initiatePayment("test-key", request));
            } catch (Exception e) {
                // Expected exceptions
            }
        }

        // Assert
        assertEquals(CircuitBreaker.State.OPEN, circuitBreaker.getState());
    }

    @Test
    void testFallbackMethodInvoked() {
        // Arrange
        PaymentRequest request = createTestPaymentRequest();
        Throwable testException = new RuntimeException("Payment service unavailable");

        // Act
        PaymentRequest fallbackResult = paymentClientFallback.initiatePaymentFallback(
                "test-key", request, testException);

        // Assert
        assertNotNull(fallbackResult);
        assertEquals("PAYMENT_SERVICE_UNAVAILABLE", fallbackResult.getStatus());
        assertEquals(request.getOrderId(), fallbackResult.getOrderId());
        assertEquals(request.getUserId(), fallbackResult.getUserId());
        assertEquals(request.getAmount(), fallbackResult.getAmount());
    }

    @Test
    void testCircuitBreakerMetrics() {
        // Arrange
        PaymentRequest request = createTestPaymentRequest();
        when(paymentClient.initiatePayment(anyString(), any(PaymentRequest.class)))
                .thenReturn(request);

        // Act
        for (int i = 0; i < 3; i++) {
            circuitBreaker.executeSupplier(() -> 
                paymentClient.initiatePayment("test-key", request));
        }

        // Assert
        CircuitBreaker.Metrics metrics = circuitBreaker.getMetrics();
        assertEquals(3, metrics.getNumberOfSuccessfulCalls());
        assertEquals(0, metrics.getNumberOfFailedCalls());
        assertTrue(metrics.getFailureRate() == 0.0f || metrics.getFailureRate() == -1.0f);
    }

    @Test
    void testPartialFailuresDoNotOpenCircuit() {
        // Arrange
        PaymentRequest request = createTestPaymentRequest();
        
        // Mock: 2 successes, 1 failure (33% failure rate, below 50% threshold)
        when(paymentClient.initiatePayment(anyString(), any(PaymentRequest.class)))
                .thenReturn(request)
                .thenReturn(request)
                .thenThrow(FeignException.ServiceUnavailable.class);

        // Act
        for (int i = 0; i < 3; i++) {
            try {
                circuitBreaker.executeSupplier(() -> 
                    paymentClient.initiatePayment("test-key", request));
            } catch (Exception e) {
                // Expected exception on last call
            }
        }

        // Assert - Circuit should remain closed as failure rate is below threshold
        assertEquals(CircuitBreaker.State.CLOSED, circuitBreaker.getState());
    }

    @Test
    void testCircuitBreakerConfiguration() {
        // Assert configuration
        CircuitBreaker.Metrics metrics = circuitBreaker.getMetrics();
        
        // Verify that the circuit breaker is properly configured
        assertNotNull(circuitBreaker.getCircuitBreakerConfig());
        assertEquals(50.0f, circuitBreaker.getCircuitBreakerConfig().getFailureRateThreshold());
        assertEquals(3, circuitBreaker.getCircuitBreakerConfig().getMinimumNumberOfCalls());
    }

    /**
     * Helper method to create a test payment request
     */
    private PaymentRequest createTestPaymentRequest() {
        return PaymentRequest.builder()
                .orderId(UUID.randomUUID())
                .userId(1L)
                .amount(100.0)
                .status("CREATED")
                .build();
    }
}
