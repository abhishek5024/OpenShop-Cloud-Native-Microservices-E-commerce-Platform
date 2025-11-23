#!/bin/bash

# Script to delete and recreate Kafka topics for the Saga pattern
# Works with Docker-based Kafka setup

set -e

BOOTSTRAP_SERVER="localhost:9092"
KAFKA_CONTAINER="kafka"

# Colors
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
RED='\033[0;31m'
NC='\033[0m'

echo "============================================"
echo "OpenShop Kafka Topic Management"
echo "============================================"
echo ""

# Check if Kafka container is running
if ! docker ps --format '{{.Names}}' | grep -q "^${KAFKA_CONTAINER}$"; then
    echo -e "${RED}Error: Kafka container is not running${NC}"
    echo ""
    echo "Please start Kafka first:"
    echo "  ./start-databases.sh"
    echo ""
    echo "Or manually start Kafka:"
    echo "  docker-compose up -d zookeeper kafka"
    exit 1
fi

echo -e "${GREEN}✓ Kafka container is running${NC}"
echo ""

# List of topics
topics=(
    "order.payment.request"
    "payment.order.response"
    "order.inventory.reserve.request"
    "inventory.order.reserve.response"
    "order.shipping.request"
    "shipping.order.response"
    "order.notification.request"
    "payment.gateway.webhook"
    "payment.refund.request"
    "order.payment.refund.response"
)

echo "Deleting existing Kafka topics..."
for topic in "${topics[@]}"; do
    docker exec $KAFKA_CONTAINER kafka-topics --delete --topic $topic --bootstrap-server $BOOTSTRAP_SERVER 2>/dev/null && \
        echo -e "  ${GREEN}✓${NC} Deleted: $topic" || \
        echo -e "  ${YELLOW}○${NC} Topic doesn't exist: $topic"
done

echo ""
echo "Waiting for topics to be fully deleted..."
sleep 5

echo ""
echo "Creating new Kafka topics..."
for topic in "${topics[@]}"; do
    docker exec $KAFKA_CONTAINER kafka-topics --create \
      --topic $topic \
      --bootstrap-server $BOOTSTRAP_SERVER \
      --partitions 3 \
      --replication-factor 1 2>/dev/null && \
        echo -e "  ${GREEN}✓${NC} Created: $topic" || \
        echo -e "  ${RED}✗${NC} Failed to create: $topic"
done

echo ""
echo "============================================"
echo -e "${GREEN}✅ Kafka topics have been reset!${NC}"
echo "============================================"
echo ""
echo "Topics in Kafka cluster:"
docker exec $KAFKA_CONTAINER kafka-topics --list --bootstrap-server $BOOTSTRAP_SERVER | grep -E "(order\.|payment\.|inventory\.|shipping\.)" || true

echo ""
echo "Useful Kafka commands:"
echo "  List topics:         docker exec kafka kafka-topics --list --bootstrap-server localhost:9092"
echo "  Describe topic:      docker exec kafka kafka-topics --describe --topic <topic-name> --bootstrap-server localhost:9092"
echo "  View messages:       docker exec kafka kafka-console-consumer --topic <topic-name> --from-beginning --bootstrap-server localhost:9092"
echo "  Produce message:     docker exec -it kafka kafka-console-producer --topic <topic-name> --bootstrap-server localhost:9092"
echo ""
