# OpenShop - Minikube Deployment

This guide provides a quick overview for deploying OpenShop to Minikube. For detailed instructions, see [k8s/MINIKUBE-DEPLOYMENT-GUIDE.md](k8s/MINIKUBE-DEPLOYMENT-GUIDE.md).

## Quick Start

### Prerequisites
- Docker Desktop or Docker Engine
- Minikube (v1.30.0+)
- kubectl (v1.27.0+)
- Maven (3.8.0+)
- Java JDK 17+

### System Requirements
- **CPU**: 4 cores minimum
- **Memory**: 8GB RAM minimum
- **Disk**: 20GB free space

## Automated Deployment (Recommended)

```bash
# 1. Start Minikube
minikube start --cpus=4 --memory=8192

# 2. Run deployment script
cd k8s
chmod +x build-and-deploy.sh cleanup.sh
./build-and-deploy.sh
```

The script will:
- ✓ Build all Docker images
- ✓ Deploy all services to Kubernetes
- ✓ Set up databases and Kafka
- ✓ Configure networking
- ✓ Display the API Gateway URL

## What Gets Deployed

### Microservices (9 services)
- **API Gateway** (Port 8080) - Entry point
- **User Service** (Port 8081) - Authentication
- **Product Service** (Port 8082) - Product catalog
- **Order Service** (Port 8083) - Order processing (Saga pattern)
- **Payment Service** (Port 8084) - Payments
- **Cart Service** (Port 8085) - Shopping cart
- **Inventory Service** (Port 8086) - Stock management
- **Notification Service** (Port 8087) - Notifications
- **Shipping Service** (Port 8088) - Shipping

### Infrastructure
- **8 PostgreSQL Databases** (one per service)
- **Apache Kafka** - Event streaming
- **Zookeeper** - Kafka coordination

## Accessing the Application

### Get API Gateway URL
```bash
minikube service api-gateway -n openshop --url
```

### Test the API
```bash
# Health check
GATEWAY_URL=$(minikube service api-gateway -n openshop --url)
curl $GATEWAY_URL/actuator/health

# Register a user
curl -X POST $GATEWAY_URL/api/auth/register \
  -H "Content-Type: application/json" \
  -d '{"username":"test","password":"test123","email":"test@example.com"}'

# List products
curl $GATEWAY_URL/api/products
```

## Monitoring

### Check Deployment Status
```bash
# View all pods
kubectl get pods -n openshop

# View all services
kubectl get services -n openshop

# Watch deployment progress
kubectl get pods -n openshop -w
```

### View Logs
```bash
# View logs for a specific service
kubectl logs -n openshop -f deployment/user-service

# View all events
kubectl get events -n openshop --sort-by='.lastTimestamp'
```

## Common Operations

### Scale a Service
```bash
kubectl scale deployment user-service -n openshop --replicas=3
```

### Restart a Service
```bash
kubectl rollout restart deployment/user-service -n openshop
```

### Port Forward (for debugging)
```bash
kubectl port-forward -n openshop svc/user-service 8081:8081
```

## Cleanup

### Remove All Resources
```bash
cd k8s
./cleanup.sh
```

### Stop Minikube
```bash
# Stop (preserves state)
minikube stop

# Delete (removes everything)
minikube delete
```

## Troubleshooting

### Pods Not Starting?
```bash
# Check pod details
kubectl describe pod -n openshop <pod-name>

# Check logs
kubectl logs -n openshop <pod-name>
```

### Can't Connect to Services?
```bash
# Verify all pods are ready
kubectl get pods -n openshop

# Check service endpoints
kubectl get endpoints -n openshop
```

### Database Issues?
```bash
# Check database logs
kubectl logs -n openshop deployment/postgres-user

# Test connection
kubectl run -it --rm psql-client --image=postgres:15-alpine --restart=Never -n openshop -- sh
```

## Architecture

```
┌─────────────────────────────────────────────────────────────┐
│                       API Gateway :8080                      │
└─────────────────────────────────────────────────────────────┘
         │         │         │         │         │
    ┌────┼─────────┼─────────┼─────────┼─────────┼────┐
    │    │         │         │         │         │    │
    ▼    ▼         ▼         ▼         ▼         ▼    ▼
┌──────┐ ┌───────┐ ┌──────┐ ┌──────┐ ┌──────┐ ┌──────┐ ┌──────┐
│User  │ │Product│ │Order │ │Cart  │ │Payment│ │Notif │ │Ship  │
│:8081 │ │:8082  │ │:8083 │ │:8085 │ │:8084  │ │:8087 │ │:8088 │
└──┬───┘ └───┬───┘ └───┬──┘ └───┬──┘ └───┬───┘ └──────┘ └───┬──┘
   │         │         │        │        │                   │
   ▼         ▼         ▼        ▼        ▼                   ▼
┌──────┐ ┌──────┐ ┌──────┐ ┌──────┐ ┌──────┐            ┌──────┐
│User  │ │Prod  │ │Order │ │Cart  │ │Pay   │            │Ship  │
│ DB   │ │ DB   │ │ DB   │ │ DB   │ │ DB   │            │ DB   │
└──────┘ └──────┘ └──┬───┘ └──────┘ └──┬───┘            └──┬───┘
                     │                  │                   │
              ┌──────┴──────────────────┴───────────────────┘
              │
              ▼
      ┌──────────────┐
      │    Kafka     │
      │   :9092      │
      └──────┬───────┘
             │
             ▼
      ┌──────────────┐
      │  Zookeeper   │
      │   :2181      │
      └──────────────┘
```

## Key Features

✓ **Saga Pattern**: Distributed transaction handling in Order Service  
✓ **Event-Driven**: Kafka-based async communication  
✓ **Service Discovery**: Kubernetes native service discovery  
✓ **Health Checks**: Liveness and readiness probes  
✓ **Resource Management**: CPU and memory limits configured  
✓ **Persistent Storage**: PersistentVolumeClaims for databases  
✓ **Configuration Management**: ConfigMaps and Secrets  

## Configuration Files

The `k8s/` directory contains:
- `00-namespace.yaml` - Namespace configuration
- `01-secrets.yaml` - Database credentials
- `02-configmap.yaml` - Service configurations
- `03-kafka-zookeeper.yaml` - Message broker setup
- `04-databases.yaml` - PostgreSQL deployments
- `05-microservices.yaml` - All microservice deployments
- `build-and-deploy.sh` - Automated deployment script
- `cleanup.sh` - Cleanup script
- `MINIKUBE-DEPLOYMENT-GUIDE.md` - Detailed documentation

## Manual Deployment

If you prefer manual control:

```bash
# 1. Start Minikube
minikube start --cpus=4 --memory=8192

# 2. Configure Docker
eval $(minikube docker-env)

# 3. Build images for each service
cd userservice && ./mvnw clean package -DskipTests && docker build -t user-service:latest . && cd ..
cd productservice && ./mvnw clean package -DskipTests && docker build -t product-service:latest . && cd ..
# ... repeat for all services

# 4. Deploy to Kubernetes
cd k8s
kubectl apply -f 00-namespace.yaml
kubectl apply -f 01-secrets.yaml
kubectl apply -f 02-configmap.yaml
kubectl apply -f 03-kafka-zookeeper.yaml
kubectl apply -f 04-databases.yaml
kubectl apply -f 05-microservices.yaml
```

## Production Considerations

When moving to production:
1. Use managed PostgreSQL (e.g., AWS RDS, Cloud SQL)
2. Use managed Kafka (e.g., Confluent Cloud, AWS MSK)
3. Implement proper secret management (HashiCorp Vault, AWS Secrets Manager)
4. Add monitoring (Prometheus, Grafana)
5. Add logging (ELK Stack, Loki)
6. Configure Ingress with TLS
7. Implement autoscaling (HPA)
8. Add network policies
9. Use resource quotas and limits
10. Implement backup strategies

## Resources

- **Detailed Guide**: [k8s/MINIKUBE-DEPLOYMENT-GUIDE.md](k8s/MINIKUBE-DEPLOYMENT-GUIDE.md)
- **Docker Compose**: [docker-compose.yml](docker-compose.yml) (local development)
- **Kubernetes Docs**: https://kubernetes.io/docs/
- **Minikube Docs**: https://minikube.sigs.k8s.io/docs/

## Support

For issues or questions:
1. Check the [Detailed Guide](k8s/MINIKUBE-DEPLOYMENT-GUIDE.md)
2. Review logs: `kubectl logs -n openshop deployment/<service-name>`
3. Check pod status: `kubectl describe pod -n openshop <pod-name>`
4. View events: `kubectl get events -n openshop`

---

**Ready to deploy?** Run `cd k8s && ./build-and-deploy.sh` and you're all set! 🚀
