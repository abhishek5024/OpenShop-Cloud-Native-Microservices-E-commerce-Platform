# Circuit Breaker Implementation for Payment Service

## Overview

This document describes the implementation of the Circuit Breaker pattern using Resilience4j for communication between the Order Service and Payment Service in the OpenShop microservices architecture.

## Problem Statement

When the Payment Service becomes unavailable or experiences high latency, the Order Service should not:
- Wait indefinitely for responses
- Cascade failures to other services
- Overwhelm the Payment Service with retry attempts

## Solution: Circuit Breaker Pattern

The Circuit Breaker pattern prevents cascading failures by:
1. Monitoring service calls for failures
2. Opening the circuit when failures exceed a threshold
3. Providing fallback responses during outages
4. Automatically attempting recovery

## Architecture

### Components

1. **Resilience4jConfig** - Central configuration for circuit breaker behavior
2. **PaymentClientFallback** - Fallback handler for failed payment operations
3. **OrderService** - Enhanced with circuit breaker annotations
4. **Application Properties** - Circuit breaker configuration parameters

### Circuit States

```
CLOSED → OPEN → HALF_OPEN → CLOSED
   ↓       ↓         ↓
Success  Failure   Testing
```

- **CLOSED**: Normal operation, all calls pass through
- **OPEN**: Circuit is broken, calls fail fast with fallback
- **HALF_OPEN**: Testing if service has recovered

## Implementation Details

### 1. Configuration (Resilience4jConfig.java)

```java
@Configuration
public class Resilience4jConfig {
    @Bean
    public CircuitBreakerConfig paymentServiceCircuitBreakerConfig() {
        return CircuitBreakerConfig.custom()
            .failureRateThreshold(50)              // Open at 50% failure rate
            .slowCallDurationThreshold(3s)         // Calls > 3s are slow
            .slowCallRateThreshold(100)            // Open at 100% slow calls
            .slidingWindowSize(10)                 // Track last 10 calls
            .minimumNumberOfCalls(5)               // Min calls before evaluation
            .waitDurationInOpenState(30s)          // Wait 30s before retry
            .permittedNumberOfCallsInHalfOpenState(3) // Allow 3 test calls
            .build();
    }
}
```

### 2. Circuit Breaker Application

```java
@Service
public class OrderService {
    @CircuitBreaker(name = "paymentService", fallbackMethod = "initiatePaymentFallback")
    private PaymentRequest initiatePaymentWithCircuitBreaker(
            String idempotencyKey, 
            PaymentRequest paymentRequest) {
        return paymentClient.initiatePayment(idempotencyKey, paymentRequest);
    }
    
    private PaymentRequest initiatePaymentFallback(
            String idempotencyKey, 
            PaymentRequest paymentRequest, 
            Throwable throwable) {
        return paymentClientFallback.initiatePaymentFallback(
            idempotencyKey, paymentRequest, throwable);
    }
}
```

### 3. Fallback Handler

```java
@Component
public class PaymentClientFallback {
    public PaymentRequest initiatePaymentFallback(
            String idempotencyKey, 
            PaymentRequest paymentRequest, 
            Throwable throwable) {
        
        log.error("Payment service unavailable for order: {}", 
                 paymentRequest.getOrderId());
        
        return PaymentRequest.builder()
            .orderId(paymentRequest.getOrderId())
            .userId(paymentRequest.getUserId())
            .amount(paymentRequest.getAmount())
            .status("PAYMENT_SERVICE_UNAVAILABLE")
            .build();
    }
}
```

## Configuration Parameters

### Circuit Breaker Settings

| Parameter | Value | Description |
|-----------|-------|-------------|
| `failureRateThreshold` | 50% | Circuit opens when 50% of calls fail |
| `slowCallDurationThreshold` | 3s | Calls taking >3s are considered slow |
| `slowCallRateThreshold` | 100% | Circuit opens when all calls are slow |
| `slidingWindowSize` | 10 | Number of calls to track |
| `minimumNumberOfCalls` | 5 | Minimum calls before calculating rates |
| `waitDurationInOpenState` | 30s | Time to wait before testing recovery |
| `permittedNumberOfCallsInHalfOpenState` | 3 | Test calls in half-open state |
| `automaticTransitionFromOpenToHalfOpenEnabled` | true | Auto-transition to half-open |

### Timeout Settings

| Parameter | Value | Description |
|-----------|-------|-------------|
| `timeoutDuration` | 5s | Max time to wait for payment service response |

## Monitoring & Observability

### Actuator Endpoints

The following endpoints are exposed for monitoring:

1. **Health Check**
   ```
   GET http://localhost:8083/actuator/health
   ```
   Shows overall health including circuit breaker state

2. **Circuit Breakers**
   ```
   GET http://localhost:8083/actuator/circuitbreakers
   ```
   Lists all circuit breakers and their states

3. **Circuit Breaker Events**
   ```
   GET http://localhost:8083/actuator/circuitbreakerevents
   ```
   Shows recent circuit breaker events

4. **Metrics**
   ```
   GET http://localhost:8083/actuator/metrics/resilience4j.circuitbreaker.calls
   ```
   Detailed metrics for circuit breaker calls

### Example Health Response

```json
{
  "status": "UP",
  "components": {
    "circuitBreakers": {
      "status": "UP",
      "details": {
        "paymentService": {
          "status": "UP",
          "details": {
            "state": "CLOSED",
            "failureRate": "0.0%",
            "slowCallRate": "0.0%",
            "bufferedCalls": 10,
            "failedCalls": 0,
            "slowCalls": 0,
            "notPermittedCalls": 0
          }
        }
      }
    }
  }
}
```

## Testing

### Unit Tests

Located in: `orderservice/src/test/java/com/openshop/orderservice/circuitbreaker/PaymentServiceCircuitBreakerTest.java`

Test scenarios:
1. ✅ Circuit breaker exists and is properly configured
2. ✅ Successful calls keep circuit closed
3. ✅ Circuit opens after failure threshold
4. ✅ Fallback method is invoked correctly
5. ✅ Metrics are tracked properly
6. ✅ Partial failures don't open circuit
7. ✅ Configuration parameters are applied

### Running Tests

```bash
cd orderservice
./mvnw test -Dtest=PaymentServiceCircuitBreakerTest
```

### Manual Testing

1. **Start Services**
   ```bash
   ./start-databases.sh
   ./start-local.sh
   ```

2. **Test Normal Operation**
   ```bash
   # Create an order - should succeed
   curl -X POST http://localhost:8083/api/orders \
     -H "Content-Type: application/json" \
     -d '{
       "userId": 1,
       "items": [{"productId": "uuid", "quantity": 1}]
     }'
   ```

3. **Simulate Payment Service Failure**
   ```bash
   # Stop payment service
   docker stop payment-service
   
   # Try to create order - should get fallback response
   curl -X POST http://localhost:8083/api/orders \
     -H "Content-Type: application/json" \
     -d '{
       "userId": 1,
       "items": [{"productId": "uuid", "quantity": 1}]
     }'
   ```

4. **Check Circuit Breaker State**
   ```bash
   curl http://localhost:8083/actuator/circuitbreakers
   curl http://localhost:8083/actuator/health
   ```

5. **Monitor Events**
   ```bash
   curl http://localhost:8083/actuator/circuitbreakerevents
   ```

## Behavior Scenarios

### Scenario 1: Payment Service Down

1. First 5 calls fail
2. Circuit breaker opens after 50% failure rate
3. Subsequent calls fail fast with fallback
4. No load on payment service
5. After 30 seconds, circuit moves to half-open
6. 3 test calls attempted
7. If successful, circuit closes

### Scenario 2: Slow Payment Service

1. Calls take >3 seconds
2. All calls marked as slow
3. Circuit breaker opens
4. Fallback responses returned quickly
5. Users get immediate feedback
6. Payment service gets time to recover

### Scenario 3: Intermittent Failures

1. 40% of calls fail (below 50% threshold)
2. Circuit remains closed
3. Service continues operating
4. Errors logged for monitoring
5. No unnecessary circuit opening

## Logging

The implementation logs the following events:

```
INFO  - Circuit breaker 'paymentService' added
DEBUG - Circuit breaker 'paymentService' recorded a successful call
WARN  - Circuit breaker 'paymentService' recorded an error
WARN  - Circuit breaker 'paymentService' state changed from CLOSED to OPEN
WARN  - Circuit breaker 'paymentService' failure rate exceeded: 51.2%
ERROR - Payment service unavailable for order: {orderId}
WARN  - Circuit breaker is OPEN for payment service
```

## Benefits

1. **Fault Isolation**: Prevents payment service failures from affecting entire system
2. **Fast Failure**: Returns errors quickly instead of waiting for timeouts
3. **Automatic Recovery**: Circuit automatically closes when service recovers
4. **Resource Protection**: Prevents overwhelming a struggling service
5. **Better UX**: Users get immediate feedback instead of hanging requests
6. **Observability**: Comprehensive metrics and health checks
7. **Configurable**: Easy to tune based on system behavior

## Maintenance

### Tuning Parameters

Monitor these metrics to tune circuit breaker:

- **Failure Rate**: Adjust `failureRateThreshold` if too sensitive/lenient
- **Response Times**: Adjust `slowCallDurationThreshold` based on SLA
- **Recovery Time**: Adjust `waitDurationInOpenState` based on service recovery patterns
- **Window Size**: Adjust `slidingWindowSize` for more/less historical context

### Common Issues

1. **Circuit Opens Too Quickly**
   - Increase `minimumNumberOfCalls`
   - Increase `failureRateThreshold`

2. **Circuit Stays Open Too Long**
   - Decrease `waitDurationInOpenState`
   - Increase `permittedNumberOfCallsInHalfOpenState`

3. **False Positives**
   - Increase `slidingWindowSize`
   - Adjust `slowCallDurationThreshold`

## Future Enhancements

1. Add retry mechanism with exponential backoff
2. Implement bulkhead pattern for resource isolation
3. Add rate limiting
4. Integrate with distributed tracing (Zipkin/Jaeger)
5. Add custom metrics dashboards (Grafana)
6. Implement alerting for circuit breaker state changes

## References

- [Resilience4j Documentation](https://resilience4j.readme.io/)
- [Circuit Breaker Pattern](https://martinfowler.com/bliki/CircuitBreaker.html)
- [Spring Cloud Circuit Breaker](https://spring.io/projects/spring-cloud-circuitbreaker)

## Support

For issues or questions:
- Check logs: `docker logs order-service`
- Monitor endpoints: `http://localhost:8083/actuator/*`
- Review metrics in application dashboard
