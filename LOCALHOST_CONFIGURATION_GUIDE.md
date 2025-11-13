# Localhost Configuration Guide

## Overview

This guide explains the localhost configuration setup for running OpenShop services locally during development. The configuration uses Spring profiles to automatically configure all inter-service communication to use localhost addresses instead of Kubernetes service names.

## Problem Statement

Previously, the application configuration files had default values pointing to Kubernetes service names (e.g., `http://payment-service:8084`), which caused issues when running services locally. The services would try to connect to non-existent service names instead of localhost addresses.

## Solution

We've implemented a **local profile** approach that:
- Keeps Kubernetes service names as defaults in the main configuration files
- Provides separate `application-local` configuration files with localhost addresses
- Automatically activates the local profile when using `./start-local.sh`
- Works seamlessly without requiring manual environment variable configuration

## Configuration Files Created

### Service Configuration Files

1. **orderservice/src/main/resources/application-local.properties**
   ```properties
   payment.service.url=http://localhost:8084
   inventory.service.url=http://localhost:8086
   cart.service.url=http://localhost:8085
   ```

2. **cartservice/src/main/resources/application-local.properties**
   ```properties
   product.service.url=http://localhost:8082
   order.service.url=http://localhost:8083
   ```

3. **productservice/src/main/resources/application-local.properties**
   ```properties
   inventory.service.url=http://localhost:8086
   ```

4. **paymentservice/src/main/resources/application-local.properties**
   ```properties
   order.service.url=http://localhost:8083
   ```

5. **apigateway/src/main/resources/application-local.yml**
   - Contains all gateway routes with localhost URLs
   - Maps all service endpoints to localhost ports

## How It Works

### Spring Profile Mechanism

Spring Boot supports multiple configuration files per environment:
- `application.properties` / `application.yml` - Default configuration (Kubernetes)
- `application-local.properties` / `application-local.yml` - Local development configuration

When you activate the `local` profile, Spring Boot:
1. Loads the default configuration first
2. Overlays the local profile configuration on top
3. Local values override default values where specified

### Automatic Profile Activation

The `start-local.sh` script has been updated to automatically activate the local profile:

```bash
mvn spring-boot:run -Dspring-boot.run.profiles=local
```

This ensures all services use localhost addresses when started via the script.

## Service Ports

All services run on the following localhost ports:

| Service              | Port |
|---------------------|------|
| API Gateway         | 8080 |
| User Service        | 8081 |
| Product Service     | 8082 |
| Order Service       | 8083 |
| Payment Service     | 8084 |
| Cart Service        | 8085 |
| Inventory Service   | 8086 |
| Notification Service| 8087 |
| Shipping Service    | 8088 |

## Usage

### Option 1: Start Databases Separately (Recommended)

For more control, start databases first, then services:

```bash
# Start PostgreSQL databases
./start-databases.sh

# Then start services
./start-local.sh
```

**Benefits:**
- Databases persist between service restarts
- Faster service restarts (no database startup delay)
- Better for development workflow

### Option 2: All-in-One Startup

Let the startup script handle everything:

```bash
./start-local.sh
```

This script:
- Checks prerequisites (Java, Maven, Docker)
- Offers to start PostgreSQL containers if not running
- Builds services (optional)
- Starts all services with the local profile automatically
- Opens each service in a separate terminal window

### Database Management Scripts

**Start databases:**
```bash
./start-databases.sh
```

**Stop databases:**
```bash
./stop-databases.sh
```

**Check database status:**
```bash
docker ps | grep postgres
```

### Manual Service Startup

To start an individual service manually:

```bash
cd <service-directory>
mvn spring-boot:run -Dspring-boot.run.profiles=local
```

For example:
```bash
cd orderservice
mvn spring-boot:run -Dspring-boot.run.profiles=local
```

### Running Without Local Profile (Kubernetes Mode)

If you want to test with Kubernetes service names (e.g., in Docker Compose):

```bash
mvn spring-boot:run
```

This uses the default configuration with Kubernetes service names.

## Benefits

1. **No Manual Configuration**: No need to set environment variables manually
2. **Clean Separation**: Development and production configurations are separate
3. **Easy Switching**: Toggle between local and Kubernetes modes easily
4. **Maintainable**: Changes to service URLs are centralized in profile files
5. **Consistent**: All services use the same approach

## Deployment Environments

### Local Development (This Guide)
- Use: `./start-local.sh` or `-Dspring-boot.run.profiles=local`
- Service URLs: localhost addresses
- Database: PostgreSQL in Docker containers

### Docker Compose
- Use: `docker-compose up`
- Service URLs: Kubernetes-style service names (default configuration)
- Database: PostgreSQL in Docker containers
- Services communicate via Docker network

### Kubernetes
- Use: `kubectl apply -f k8s/`
- Service URLs: Kubernetes service names (default configuration)
- Database: PostgreSQL pods
- Services communicate via Kubernetes service discovery

## Troubleshooting

### Service Can't Connect to Another Service

**Problem**: Service logs show connection errors to other services.

**Solution**: Ensure you're using the local profile:
```bash
mvn spring-boot:run -Dspring-boot.run.profiles=local
```

### Port Already in Use

**Problem**: Service fails to start with "port already in use" error.

**Solution**: 
1. Check if another instance is running: `lsof -i :<port>`
2. Stop the conflicting process or use a different port

### PostgreSQL Connection Errors

**Problem**: Service can't connect to PostgreSQL.

**Solution**:
1. Ensure PostgreSQL containers are running: `docker ps | grep postgres`
2. Start containers: `docker-compose up -d postgres-<service-name>`
3. Verify connectivity: `nc -z localhost <port>`

### Profile Not Loading

**Problem**: Service still tries to use Kubernetes service names.

**Solution**:
1. Verify the profile parameter: `-Dspring-boot.run.profiles=local`
2. Check that application-local files exist in src/main/resources
3. Look for "The following profiles are active: local" in startup logs

## Testing the Configuration

### Verify Profile Activation

When a service starts with the local profile, you should see this in the logs:

```
The following profiles are active: local
```

### Test Inter-Service Communication

1. Start User Service: `cd userservice && mvn spring-boot:run -Dspring-boot.run.profiles=local`
2. Start Product Service: `cd productservice && mvn spring-boot:run -Dspring-boot.run.profiles=local`
3. Make a request that requires inter-service communication
4. Check logs to verify localhost URLs are being used

### Verify API Gateway Routes

Test that the API Gateway correctly routes to localhost services:

```bash
# Health check
curl http://localhost:8080/actuator/health

# Test user service route
curl http://localhost:8080/api/auth/login

# Test product service route
curl http://localhost:8080/graphql/products
```

## Configuration File Locations

All local profile configuration files are located in:

```
<service-name>/src/main/resources/application-local.{properties|yml}
```

These files are version-controlled and should be committed to the repository.

## Future Enhancements

Possible improvements to consider:

1. **Additional Profiles**: Create profiles for other environments (dev, staging, prod)
2. **Property Externalization**: Move sensitive values to external configuration
3. **Service Discovery**: Implement service discovery for dynamic URL resolution
4. **Configuration Server**: Centralize configuration using Spring Cloud Config

## Related Documentation

- [LOCAL_DEVELOPMENT.md](LOCAL_DEVELOPMENT.md) - General local development guide
- [POSTGRESQL_MIGRATION_GUIDE.md](POSTGRESQL_MIGRATION_GUIDE.md) - Database setup
- [README.md](README.md) - Project overview
- [k8s/README.md](k8s/README.md) - Kubernetes deployment

## Summary

The localhost configuration provides a clean, maintainable way to run OpenShop services locally:

✅ Automatic localhost URL configuration via profiles  
✅ No manual environment variable setup required  
✅ Seamless switching between local and Kubernetes modes  
✅ Consistent approach across all services  
✅ Easy to use with `./start-local.sh`  

For most development work, simply run `./start-local.sh` and the configuration will handle everything automatically.
