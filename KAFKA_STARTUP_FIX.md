# Kafka Startup Fix

## Problem
Kafka was failing to start and become healthy within the expected timeframe (180+ seconds), showing:
- Status: Running (Ready: False)
- Warning: "port is deprecated. Please use KAFKA_ADVERTISED_LISTENERS instead"
- Kafka stuck in startup phase

## Root Causes
1. **Missing KAFKA_LISTENERS configuration**: Kafka wasn't explicitly binding to the network interfaces
2. **Inadequate healthcheck settings**: The healthcheck timeout and retry settings were too aggressive for Kafka's startup time
3. **Verbose logging**: Excessive debug logs were cluttering output and potentially slowing startup

## Solutions Applied

### 1. Added KAFKA_LISTENERS Configuration
```yaml
KAFKA_LISTENERS: PLAINTEXT://0.0.0.0:29092,PLAINTEXT_HOST://0.0.0.0:9092
```
This explicitly tells Kafka to listen on all network interfaces for both internal (29092) and external (9092) ports.

### 2. Improved Healthcheck Configuration
Changed from:
```yaml
healthcheck:
  test: ["CMD", "kafka-broker-api-versions", "--bootstrap-server", "localhost:9092"]
  interval: 10s
  timeout: 10s
  retries: 5
  start_period: 40s
```

To:
```yaml
healthcheck:
  test: ["CMD-SHELL", "kafka-broker-api-versions --bootstrap-server localhost:9092 || exit 1"]
  interval: 15s
  timeout: 10s
  retries: 10
  start_period: 60s
```

**Key improvements:**
- Increased `start_period` from 40s to 60s to give Kafka more time to initialize
- Increased `retries` from 5 to 10 for more resilience
- Increased `interval` from 10s to 15s to reduce check frequency
- Changed to `CMD-SHELL` format with explicit exit code

### 3. Reduced Log Verbosity
Added environment variables to reduce log noise:
```yaml
KAFKA_LOG4J_ROOT_LOGLEVEL: WARN
KAFKA_TOOLS_LOG4J_LOGLEVEL: ERROR
```

## Results
After applying these fixes:
- Kafka starts successfully and becomes healthy within ~37 seconds
- No more "port is deprecated" warnings
- Healthcheck passes consistently
- Services dependent on Kafka can now start properly

## Verification
```bash
# Check Kafka status
docker ps --filter name=kafka --format "table {{.Names}}\t{{.Status}}"

# Output shows:
# NAMES     STATUS
# kafka     Up 37 seconds (healthy)
```

## Related Services
These microservices depend on Kafka and will now start properly:
- inventory-service
- payment-service
- order-service
- shipping-service

## Date Fixed
November 28, 2025
