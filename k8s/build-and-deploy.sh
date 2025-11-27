#!/bin/bash

# OpenShop Minikube Build and Deploy Script
# This script builds all Docker images and deploys them to Minikube

set -e  # Exit on error

echo "=========================================="
echo "OpenShop Minikube Deployment Script"
echo "=========================================="

# Colors for output
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
NC='\033[0m' # No Color

# Function to print colored output
print_info() {
    echo -e "${GREEN}[INFO]${NC} $1"
}

print_warn() {
    echo -e "${YELLOW}[WARN]${NC} $1"
}

print_error() {
    echo -e "${RED}[ERROR]${NC} $1"
}

# Check if Minikube is running
print_info "Checking Minikube status..."
if ! minikube status > /dev/null 2>&1; then
    print_error "Minikube is not running. Please start Minikube first with: minikube start --cpus=4 --memory=8192"
    exit 1
fi

print_info "Minikube is running!"

# Configure Docker to use Minikube's Docker daemon
print_info "Configuring Docker to use Minikube's Docker daemon..."
eval $(minikube -p minikube docker-env)

# Navigate to project root
cd "$(dirname "$0")/.."

# Build all services
print_info "Building all microservices..."

services=("userservice" "productservice" "orderservice" "paymentservice" "cartservice" "inventoryservice" "shippingservice" "notificationservice" "apigateway")

for service in "${services[@]}"; do
    print_info "Building $service..."
    
    # Navigate to service directory
    cd "$service"
    
    # Build with Maven
    print_info "Running Maven build for $service..."
    ./mvnw clean package -DskipTests
    
    # Build Docker image
    print_info "Building Docker image for $service..."
    
    # Determine image name based on service
    if [ "$service" = "apigateway" ]; then
        image_name="api-gateway:latest"
    else
        image_name="${service/service/}-service:latest"
    fi
    
    docker build -t "$image_name" .
    
    # Navigate back to project root
    cd ..
    
    print_info "✓ $service built successfully!"
done

print_info "All services built successfully!"

# Deploy to Kubernetes
print_info "Deploying to Kubernetes..."

cd k8s

# Apply configurations in order
print_info "Creating namespace..."
kubectl apply -f 00-namespace.yaml

print_info "Creating secrets..."
kubectl apply -f 01-secrets.yaml

print_info "Creating config maps..."
kubectl apply -f 02-configmap.yaml

print_info "Deploying Kafka and Zookeeper..."
kubectl apply -f 03-kafka-zookeeper.yaml

print_info "Deploying databases..."
kubectl apply -f 04-databases.yaml

print_info "Waiting for databases to be ready (this may take a few minutes)..."
kubectl wait --namespace=openshop --for=condition=ready pod -l app=postgres-user --timeout=300s || print_warn "postgres-user not ready yet"
kubectl wait --namespace=openshop --for=condition=ready pod -l app=postgres-product --timeout=300s || print_warn "postgres-product not ready yet"
kubectl wait --namespace=openshop --for=condition=ready pod -l app=postgres-order --timeout=300s || print_warn "postgres-order not ready yet"

print_info "Waiting for Kafka to be ready..."
kubectl wait --namespace=openshop --for=condition=ready pod -l app=kafka --timeout=300s || print_warn "kafka not ready yet"

print_info "Deploying microservices..."
kubectl apply -f 05-microservices.yaml

print_info "Waiting for services to be ready (this may take several minutes)..."
sleep 30

echo ""
print_info "=========================================="
print_info "Deployment Status"
print_info "=========================================="

# Show deployment status
kubectl get pods -n openshop
echo ""
kubectl get services -n openshop

echo ""
print_info "=========================================="
print_info "Deployment Complete!"
print_info "=========================================="

# Get API Gateway URL
print_info "Getting API Gateway URL..."
GATEWAY_URL=$(minikube service api-gateway -n openshop --url)

echo ""
print_info "API Gateway is accessible at: $GATEWAY_URL"
echo ""
print_info "To access the API Gateway, use:"
echo -e "${GREEN}minikube service api-gateway -n openshop${NC}"
echo ""
print_info "To view logs for a service:"
echo -e "${GREEN}kubectl logs -n openshop -f deployment/<service-name>${NC}"
echo ""
print_info "To check pod status:"
echo -e "${GREEN}kubectl get pods -n openshop${NC}"
echo ""
print_info "To check service status:"
echo -e "${GREEN}kubectl get services -n openshop${NC}"
echo ""

print_warn "Note: It may take a few minutes for all services to be fully ready."
print_warn "You can monitor the status with: kubectl get pods -n openshop -w"
