# Ride Dispatch Platform

A production-grade backend system simulating an Uber-like ride dispatch platform built with Spring Boot, PostgreSQL, Redis, and Kafka.

## System Architecture

```
┌─────────────┐     ┌──────────────┐     ┌─────────────────┐
│  REST API    │────▶│  Ride Service │────▶│  Kafka Producer  │
│  Controllers │     │  Driver Svc   │     │  (ride-requests) │
└─────────────┘     └──────────────┘     └────────┬────────┘
                                                   │
                    ┌──────────────┐     ┌─────────▼────────┐
                    │  PostgreSQL  │◀────│  Dispatch Worker  │
                    │  (persistent)│     │  (Kafka Consumer) │
                    └──────────────┘     └─────────┬────────┘
                                                   │
                    ┌──────────────┐     ┌─────────▼────────┐
                    │    Redis     │◀───▶│  Dispatch Engine  │
                    │  (locations) │     │  (matching algo)  │
                    └──────────────┘     └──────────────────┘
```

### Components

| Component | Responsibility |
|-----------|---------------|
| **Ride Service** | Ride request lifecycle (create, start, complete, cancel) |
| **Driver Service** | Driver registration, location updates, status management |
| **Dispatch Service** | Orchestrates async driver matching with retry logic |
| **Location Service** | Redis GEO-backed driver location index (GEOADD/GEOSEARCH) |
| **Geohash Index Service** | Geohash-prefix zone index for density queries and surge pricing |
| **Dispatch Engine** | Redis GEO nearest-driver matching with pre-sorted results |
| **Surge Pricing Engine** | Global + zone-level dynamic pricing using geohash density |
| **Dispatch Worker** | Kafka consumer pool (6 concurrent) for async dispatch |
| **Location Sync Worker** | Periodic DB→Redis GEO + geohash sync (60s interval) |
| **Rate Limit Interceptor** | Bucket4j token-bucket rate limiting per client IP |

## Dispatch Algorithm

1. Rider submits ride request via REST API
2. Ride is persisted in PostgreSQL with status `REQUESTED`
3. `RideRequestedEvent` published to Kafka topic `ride-requests`
4. `DispatchWorker` consumes the event asynchronously
5. `DispatchEngine` queries Redis using `GEOSEARCH` for nearby online drivers (O(log N) lookup)
6. Results returned pre-sorted by distance from Redis; nearest driver selected
7. Closest driver assigned; ride status → `DRIVER_ASSIGNED`, driver status → `BUSY`
8. If no driver found, retry with expanded radius (up to 3 attempts, radius grows by 50% each retry)

### Matching Logic
- **Redis GEO Index**: Drivers stored via `GEOADD` in a sorted set with geohash scoring. `GEOSEARCH` returns candidates pre-sorted by distance in a single O(log N + M) operation.
- **Geohash Zone Index**: Secondary geohash-prefix index (precision 6, ~1.2km cells) in Redis SETs for zone-level analytics and surge pricing.
- **Distance**: Server-side from Redis GEO; Haversine formula for fare calculation.
- **Radius Expansion**: 5km → 7.5km → 10km → max 15km across retry attempts.
- **ETA Estimation**: Distance × 1.4 (road factor) ÷ 30 km/h average city speed.

## Database Schema

### drivers
| Column | Type | Description |
|--------|------|-------------|
| id | UUID (PK) | Driver identifier |
| name | VARCHAR | Driver name |
| email | VARCHAR (unique) | Email address |
| phone | VARCHAR | Phone number |
| vehicle_type | VARCHAR | STANDARD, PREMIUM, XL |
| license_plate | VARCHAR | Vehicle plate |
| latitude | DOUBLE | Current latitude |
| longitude | DOUBLE | Current longitude |
| status | VARCHAR | ONLINE, OFFLINE, BUSY |
| rating | DOUBLE | Average rating (1-5) |
| total_rides | INTEGER | Completed ride count |

### riders
| Column | Type | Description |
|--------|------|-------------|
| id | UUID (PK) | Rider identifier |
| name | VARCHAR | Rider name |
| email | VARCHAR (unique) | Email address |
| phone | VARCHAR | Phone number |
| rating | DOUBLE | Average rating |

### rides
| Column | Type | Description |
|--------|------|-------------|
| id | UUID (PK) | Ride identifier |
| rider_id | UUID (FK) | Reference to rider |
| driver_id | UUID (FK) | Reference to assigned driver |
| pickup_lat/lng | DOUBLE | Pickup coordinates |
| drop_lat/lng | DOUBLE | Destination coordinates |
| status | VARCHAR | REQUESTED → DRIVER_ASSIGNED → RIDE_STARTED → RIDE_COMPLETED |
| ride_type | VARCHAR | STANDARD, PREMIUM, XL |
| estimated_fare | DECIMAL | Estimated ride cost |
| actual_fare | DECIMAL | Final cost on completion |
| surge_multiplier | DECIMAL | Surge pricing factor |
| estimated_eta_minutes | INTEGER | Driver arrival ETA |
| distance_km | DOUBLE | Ride distance |

## Scalability Considerations

### Designed for 100K drivers, 1M rides/day

- **Redis GEO Index**: `GEOADD`/`GEOSEARCH` — O(log N + M) nearest-neighbor lookup in a single Redis command. Handles millions of location updates/sec.
- **Geohash Zone Index**: Precision-6 geohash cells (~1.2km) for O(1) driver density queries used by surge pricing.
- **Kafka Worker Pool**: 6 concurrent dispatch consumers (matching partition count) with per-record ack, retry backoff (3x, 1s), and dead-letter logging.
- **Kafka Location Pool**: 6 concurrent location consumers in batch mode for high-throughput ingestion.
- **API Rate Limiting**: Bucket4j token-bucket rate limiter per client — 2 req/s on `/drivers/location`, 5 req/min on `/rides/request`. Returns `429` with `Retry-After` header.
- **Connection Pooling**: HikariCP with 20 max connections, configurable per deployment.
- **Location TTL**: Driver metadata auto-expires in 5 minutes; periodic sync worker reconciles DB → Redis every 60s.
- **Database Indexes**: Targeted indexes on status, rider/driver foreign keys, and location columns.

### Production Scaling Path
- Horizontal scaling: Run multiple app instances behind a load balancer
- Kafka partitioning: Partition by geographic region for locality
- Redis Cluster: Shard GEO key by region prefix
- Read replicas: PostgreSQL replicas for read-heavy ride status queries
- Distributed rate limiting: Move Bucket4j state to Redis for cross-instance enforcement

## How to Run

### Prerequisites
- Docker and Docker Compose
- Java 23+ and Maven (for local development)

### Docker (recommended)

```bash
# Start all services (app + PostgreSQL + Redis + Kafka)
docker-compose up --build

# App available at http://localhost:8080
```

### Local Development

```bash
# Start infrastructure only
docker-compose up postgres redis kafka zookeeper

# Run the application
./mvnw spring-boot:run

# Run tests
./mvnw test
```

## API Documentation

### Driver Endpoints

#### Register a Driver
```bash
POST /drivers/register
{
  "name": "John Driver",
  "email": "john@driver.com",
  "phone": "+1-555-0100",
  "vehicleType": "STANDARD",
  "licensePlate": "XYZ-1234"
}
```

#### Update Driver Location
```bash
POST /drivers/location
{
  "driverId": "d1000000-0000-0000-0000-000000000001",
  "latitude": 37.7749,
  "longitude": -122.4194
}
```

#### Update Driver Status
```bash
POST /drivers/status
{
  "driverId": "d1000000-0000-0000-0000-000000000001",
  "status": "ONLINE"
}
```

### Ride Endpoints

#### Request a Ride
```bash
POST /rides/request
{
  "riderId": "a1000000-0000-0000-0000-000000000001",
  "pickupLat": 37.7749,
  "pickupLng": -122.4194,
  "dropLat": 37.7949,
  "dropLng": -122.3994,
  "rideType": "STANDARD"
}
```

#### Get Ride Status
```bash
GET /rides/{rideId}
```

#### Start a Ride
```bash
POST /rides/start?rideId={rideId}
```

#### Complete a Ride
```bash
POST /rides/complete?rideId={rideId}
```

#### Cancel a Ride
```bash
POST /rides/cancel
{
  "rideId": "{rideId}",
  "cancelledBy": "RIDER",
  "reason": "Changed plans"
}
```

#### Rate a Driver
```bash
POST /rides/rate-driver
{
  "rideId": "{rideId}",
  "rating": 5
}
```

### Example Full Flow

```bash
# 1. Update driver location (using seed driver)
curl -X POST http://localhost:8080/drivers/location \
  -H "Content-Type: application/json" \
  -d '{"driverId":"d1000000-0000-0000-0000-000000000001","latitude":37.7749,"longitude":-122.4194}'

# 2. Request a ride (using seed rider)
curl -X POST http://localhost:8080/rides/request \
  -H "Content-Type: application/json" \
  -d '{"riderId":"a1000000-0000-0000-0000-000000000001","pickupLat":37.7749,"pickupLng":-122.4194,"dropLat":37.7949,"dropLng":-122.3994}'

# 3. Check ride status (replace {rideId} with actual ID from step 2)
curl http://localhost:8080/rides/{rideId}

# 4. Start the ride
curl -X POST "http://localhost:8080/rides/start?rideId={rideId}"

# 5. Complete the ride
curl -X POST "http://localhost:8080/rides/complete?rideId={rideId}"

# 6. Rate the driver
curl -X POST http://localhost:8080/rides/rate-driver \
  -H "Content-Type: application/json" \
  -d '{"rideId":"{rideId}","rating":5}'
```

## Bonus Features

- **Surge Pricing**: Global + zone-level dynamic multiplier using geohash driver density
- **Ride Cancellation**: Both rider and driver can cancel with reason tracking
- **Driver Re-dispatch**: When driver cancels, system auto-creates a new ride request
- **Driver Rating System**: Weighted rolling average updated on ride completion
- **ETA Calculation**: Estimated time of arrival based on distance with road factor
- **Location Sync**: Background worker ensures Redis GEO + geohash index stay in sync
- **Rate Limiting**: Per-client token bucket rate limiting with Retry-After headers
- **Kafka Worker Pools**: Concurrent consumers with error handlers and configurable concurrency

## Tech Stack

| Component | Technology |
|-----------|-----------|
| Framework | Spring Boot 3.2 |
| Language | Java 23 |
| Database | PostgreSQL 16 |
| Cache | Redis 7 |
| Queue | Apache Kafka |
| Migrations | Flyway |
| Build | Maven |
| Containers | Docker + Docker Compose |
| Rate Limiting | Bucket4j |
| Testing | JUnit 5, Mockito, MockMvc |
