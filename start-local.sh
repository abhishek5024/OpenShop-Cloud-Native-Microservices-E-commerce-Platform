#!/bin/bash

# OpenShop Local Startup Script
# This script starts all services locally for development

set -e

echo "============================================"
echo "OpenShop Local Development Startup"
echo "============================================"
echo ""

# Colors for output
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
RED='\033[0;31m'
NC='\033[0m' # No Color

# Check prerequisites
check_prerequisites() {
    echo "Checking prerequisites..."
    
    if ! command -v java &> /dev/null; then
        echo -e "${RED}Error: Java is not installed${NC}"
        exit 1
    fi
    
    if ! command -v mvn &> /dev/null; then
        echo -e "${RED}Error: Maven is not installed${NC}"
        exit 1
    fi
    
    echo -e "${GREEN}✓ Java found: $(java -version 2>&1 | head -n 1)${NC}"
    echo -e "${GREEN}✓ Maven found: $(mvn -version | head -n 1)${NC}"
    echo ""
}

# Build all services
build_services() {
    echo "Building all services..."
    mvn clean install -DskipTests
    echo -e "${GREEN}✓ Build complete${NC}"
    echo ""
}

# Function to start a service in a new terminal
start_service() {
    local service_name=$1
    local service_dir=$2
    local port=$3
    local env_vars=$4
    
    echo -e "${YELLOW}Starting $service_name on port $port...${NC}"
    
    # Use osascript for macOS to open new terminal windows
    if [[ "$OSTYPE" == "darwin"* ]]; then
        osascript <<EOF
tell application "Terminal"
    do script "cd '$PWD/$service_dir' && $env_vars mvn spring-boot:run"
end tell
EOF
    # Use gnome-terminal for Linux
    elif command -v gnome-terminal &> /dev/null; then
        gnome-terminal -- bash -c "cd '$PWD/$service_dir' && $env_vars mvn spring-boot:run; exec bash"
    # Use xterm as fallback
    elif command -v xterm &> /dev/null; then
        xterm -e "cd '$PWD/$service_dir' && $env_vars mvn spring-boot:run" &
    else
        echo -e "${RED}Could not find a terminal emulator. Please start services manually.${NC}"
        exit 1
    fi
    
    sleep 2
}

# Wait for service to be ready
wait_for_service() {
    local service_name=$1
    local port=$2
    local max_attempts=30
    local attempt=0
    
    echo -n "Waiting for $service_name to start on port $port..."
    
    while [ $attempt -lt $max_attempts ]; do
        if curl -s http://localhost:$port/actuator/health > /dev/null 2>&1; then
            echo -e " ${GREEN}✓${NC}"
            return 0
        fi
        echo -n "."
        sleep 2
        attempt=$((attempt + 1))
    done
    
    echo -e " ${RED}✗ (timeout)${NC}"
    echo -e "${YELLOW}Warning: $service_name did not start within expected time${NC}"
    return 1
}

# Main execution
main() {
    check_prerequisites
    
    echo "Do you want to rebuild all services? (y/n)"
    read -r response
    if [[ "$response" =~ ^[Yy]$ ]]; then
        build_services
    fi
    
    echo ""
    echo "Starting services in order..."
    echo "============================================"
    echo ""
    
    # Start services in dependency order
    start_service "User Service" "userservice" "8081" ""
    wait_for_service "User Service" "8081"
    
    start_service "Inventory Service" "inventoryservice" "8086" ""
    wait_for_service "Inventory Service" "8086"
    
    start_service "Product Service" "productservice" "8082" "export INVENTORY_SERVICE_URL=http://localhost:8086 &&"
    wait_for_service "Product Service" "8082"
    
    start_service "Payment Service" "paymentservice" "8086" ""
    wait_for_service "Payment Service" "8086"
    
    start_service "Order Service" "orderservice" "8083" "export PAYMENT_SERVICE_URL=http://localhost:8086 && export INVENTORY_SERVICE_URL=http://localhost:8086 &&"
    wait_for_service "Order Service" "8083"
    
    start_service "Cart Service" "cartservice" "8085" "export PRODUCT_SERVICE_URL=http://localhost:8082 && export ORDER_SERVICE_URL=http://localhost:8083 &&"
    wait_for_service "Cart Service" "8085"
    
    start_service "Notification Service" "notificationservice" "8087" ""
    wait_for_service "Notification Service" "8087"
    
    start_service "Shipping Service" "shippingservice" "8088" ""
    wait_for_service "Shipping Service" "8088"
    
    start_service "API Gateway" "apigateway" "8080" "export USER_SERVICE_URL=http://localhost:8081 && export PRODUCT_SERVICE_URL=http://localhost:8082 && export ORDER_SERVICE_URL=http://localhost:8083 && export CART_SERVICE_URL=http://localhost:8085 && export INVENTORY_SERVICE_URL=http://localhost:8086 && export PAYMENT_SERVICE_URL=http://localhost:8086 && export NOTIFICATION_SERVICE_URL=http://localhost:8087 && export SHIPPING_SERVICE_URL=http://localhost:8088 &&"
    wait_for_service "API Gateway" "8080"
    
    echo ""
    echo "============================================"
    echo -e "${GREEN}All services started successfully!${NC}"
    echo "============================================"
    echo ""
    echo "Service URLs:"
    echo "  API Gateway:         http://localhost:8080"
    echo "  User Service:        http://localhost:8081"
    echo "  Product Service:     http://localhost:8082"
    echo "  Order Service:       http://localhost:8083"
    echo "  Cart Service:        http://localhost:8085"
    echo "  Inventory Service:   http://localhost:8086"
    echo "  Payment Service:     http://localhost:8086"
    echo "  Notification Service: http://localhost:8087"
    echo "  Shipping Service:    http://localhost:8088"
    echo ""
    echo "Check the logs in each terminal window for details."
    echo ""
    echo "To test the API, try:"
    echo "  curl http://localhost:8080/actuator/health"
    echo ""
}

main
