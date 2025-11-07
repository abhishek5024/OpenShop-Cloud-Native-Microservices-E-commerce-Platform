#!/bin/bash

# Build script for all OpenShop services

set -e

echo "============================================"
echo "OpenShop Build Script"
echo "============================================"
echo ""

# Colors
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
RED='\033[0;31m'
NC='\033[0m'

# Check if Maven is installed
if ! command -v mvn &> /dev/null; then
    echo -e "${RED}Error: Maven is not installed${NC}"
    exit 1
fi

echo -e "${GREEN}✓ Maven found: $(mvn -version | head -n 1)${NC}"
echo ""

# List of services to build
services=(
    "userservice"
    "productservice"
    "orderservice"
    "paymentservice"
    "cartservice"
    "inventoryservice"
    "notificationservice"
    "shippingservice"
    "apigateway"
)

# Build all services
echo "Building all services..."
echo "This may take a few minutes..."
echo ""

failed_services=()

for service in "${services[@]}"; do
    echo -e "${YELLOW}Building $service...${NC}"
    cd "$service"
    
    if mvn clean install -DskipTests; then
        echo -e "${GREEN}✓ $service built successfully${NC}"
    else
        echo -e "${RED}✗ $service build failed${NC}"
        failed_services+=("$service")
    fi
    
    cd ..
    echo ""
done

echo "============================================"
if [ ${#failed_services[@]} -eq 0 ]; then
    echo -e "${GREEN}✓ All services built successfully!${NC}"
    echo "============================================"
    echo ""
    echo "Next steps:"
    echo "1. Run locally: ./start-local.sh"
    echo "2. Run with Docker Compose:"
    echo "   - Create Dockerfiles: ./create-dockerfiles.sh"
    echo "   - Build images: docker-compose build"
    echo "   - Start services: docker-compose up -d"
    echo "3. Deploy to Kubernetes: See k8s/README.md"
else
    echo -e "${RED}✗ Build completed with failures${NC}"
    echo "============================================"
    echo ""
    echo "Failed services:"
    for service in "${failed_services[@]}"; do
        echo -e "  ${RED}✗ $service${NC}"
    done
    echo ""
    echo "Please check the error messages above and fix any issues."
    exit 1
fi
