#!/bin/bash

# Stop script for all OpenShop services
# This script stops services running both in Docker and locally

set -e

echo "============================================"
echo "OpenShop Stop Script"
echo "============================================"
echo ""

# Colors
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
RED='\033[0;31m'
BLUE='\033[0;34m'
NC='\033[0m'

# Track what was stopped
stopped_docker=false
stopped_local=false

# Function to stop Docker Compose services
stop_docker_services() {
    echo -e "${BLUE}Checking for Docker Compose services...${NC}"
    
    if [ -f "docker-compose.yml" ]; then
        # Check if any containers are running
        if docker-compose ps -q 2>/dev/null | grep -q .; then
            echo -e "${YELLOW}Stopping Docker Compose services...${NC}"
            docker-compose down
            echo -e "${GREEN}✓ Docker Compose services stopped${NC}"
            stopped_docker=true
        else
            echo -e "${YELLOW}No Docker Compose services running${NC}"
        fi
    else
        echo -e "${YELLOW}No docker-compose.yml found${NC}"
    fi
    echo ""
}

# Function to stop locally running Spring Boot services
stop_local_services() {
    echo -e "${BLUE}Checking for locally running Spring Boot services...${NC}"
    
    # List of service ports
    local ports=(8080 8081 8082 8083 8084 8085 8086 8087 8088)
    local services_found=false
    local pids_to_kill=()
    
    # Find all Java processes running Spring Boot
    if command -v pgrep &> /dev/null; then
        # Get all Java processes
        local java_pids=$(pgrep -f "spring-boot" 2>/dev/null || true)
        
        if [ -n "$java_pids" ]; then
            echo -e "${YELLOW}Found Spring Boot processes:${NC}"
            for pid in $java_pids; do
                # Get process details
                local process_info=$(ps -p $pid -o command= 2>/dev/null || true)
                if [ -n "$process_info" ]; then
                    echo "  PID $pid: $(echo $process_info | cut -c1-80)..."
                    pids_to_kill+=($pid)
                    services_found=true
                fi
            done
        fi
    fi
    
    # Also check for processes listening on our service ports
    for port in "${ports[@]}"; do
        if command -v lsof &> /dev/null; then
            local pid=$(lsof -ti :$port 2>/dev/null || true)
            if [ -n "$pid" ]; then
                # Check if we haven't already added this PID
                if [[ ! " ${pids_to_kill[@]} " =~ " ${pid} " ]]; then
                    local process_info=$(ps -p $pid -o command= 2>/dev/null || true)
                    echo -e "${YELLOW}Found process on port $port:${NC}"
                    echo "  PID $pid: $(echo $process_info | cut -c1-80)..."
                    pids_to_kill+=($pid)
                    services_found=true
                fi
            fi
        fi
    done
    
    if [ "$services_found" = true ]; then
        echo ""
        echo -e "${YELLOW}Stopping ${#pids_to_kill[@]} local service(s)...${NC}"
        
        for pid in "${pids_to_kill[@]}"; do
            if kill -0 $pid 2>/dev/null; then
                echo -n "  Stopping PID $pid..."
                kill $pid 2>/dev/null || true
                
                # Wait up to 10 seconds for graceful shutdown
                local waited=0
                while kill -0 $pid 2>/dev/null && [ $waited -lt 10 ]; do
                    sleep 1
                    waited=$((waited + 1))
                done
                
                # Force kill if still running
                if kill -0 $pid 2>/dev/null; then
                    echo -n " (force killing)..."
                    kill -9 $pid 2>/dev/null || true
                    sleep 1
                fi
                
                if ! kill -0 $pid 2>/dev/null; then
                    echo -e " ${GREEN}✓${NC}"
                else
                    echo -e " ${RED}✗ (failed)${NC}"
                fi
            fi
        done
        
        stopped_local=true
        echo -e "${GREEN}✓ Local services stopped${NC}"
    else
        echo -e "${YELLOW}No locally running services found${NC}"
    fi
    echo ""
}

# Function to close Terminal windows (macOS specific)
close_terminal_windows() {
    if [[ "$OSTYPE" == "darwin"* ]]; then
        echo -e "${BLUE}Checking for Terminal windows...${NC}"
        
        # Count Terminal windows (excluding the current one)
        local terminal_count=$(osascript -e 'tell application "Terminal" to count windows' 2>/dev/null || echo "0")
        
        if [ "$terminal_count" -gt 1 ]; then
            echo -e "${YELLOW}Found $terminal_count Terminal windows${NC}"
            echo "Do you want to close all Terminal windows (except this one)? (y/n)"
            read -r response
            
            if [[ "$response" =~ ^[Yy]$ ]]; then
                osascript <<EOF 2>/dev/null || true
tell application "Terminal"
    set windowCount to count windows
    if windowCount > 1 then
        repeat with i from 2 to windowCount
            try
                close window 2
            end try
        end repeat
    end if
end tell
EOF
                echo -e "${GREEN}✓ Terminal windows closed${NC}"
            else
                echo -e "${YELLOW}Skipping Terminal window cleanup${NC}"
            fi
        else
            echo -e "${YELLOW}No additional Terminal windows to close${NC}"
        fi
        echo ""
    fi
}

# Main execution
main() {
    # Stop Docker services first
    stop_docker_services
    
    # Stop local services
    stop_local_services
    
    # Offer to close Terminal windows (macOS only)
    if [ "$stopped_local" = true ]; then
        close_terminal_windows
    fi
    
    # Summary
    echo "============================================"
    if [ "$stopped_docker" = true ] || [ "$stopped_local" = true ]; then
        echo -e "${GREEN}✓ OpenShop services stopped successfully!${NC}"
        echo "============================================"
        echo ""
        if [ "$stopped_docker" = true ]; then
            echo "  - Docker Compose services stopped"
        fi
        if [ "$stopped_local" = true ]; then
            echo "  - Local services stopped"
        fi
    else
        echo -e "${YELLOW}No running services found${NC}"
        echo "============================================"
    fi
    echo ""
    echo "To start services again:"
    echo "  - Locally: ./start-local.sh"
    echo "  - Docker: docker-compose up -d"
    echo ""
}

# Run main function
main
