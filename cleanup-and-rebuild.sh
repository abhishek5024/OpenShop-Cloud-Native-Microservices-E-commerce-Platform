#!/bin/bash

echo "🧹 Cleaning up all service target directories..."

# Clean all service targets
rm -rf orderservice/target
rm -rf paymentservice/target
rm -rf inventoryservice/target
rm -rf shippingservice/target
rm -rf common-events/target

echo "✅ Target directories cleaned"
echo ""
echo "🔨 Rebuilding common-events package..."

# Rebuild common-events
cd common-events
mvn clean install -DskipTests
cd ..

echo ""
echo "✅ Common-events package rebuilt successfully"
echo ""
echo "⚠️  IMPORTANT: Now you need to:"
echo "1. Stop all running services"
echo "✅ Common-events package rebuilt successfully"
echo ""
echo "⚠️  IMPORTANT: Now you need to:"
