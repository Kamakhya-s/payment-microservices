# Event-Driven Payment Microservices

A distributed, event-driven payments platform built with **Java 17**, **Spring Boot 3**, **Apache Kafka**, and **PostgreSQL**. Demonstrates production patterns including idempotency, optimistic locking, circuit breakers, dead-letter queues, and observability.

---

## Architecture

```
┌──────────────────┐     REST      ┌─────────────────────┐
│   API Client     │──────────────▶│   payment-service   │
└──────────────────┘               │  (Java 17, SB3, PG) │
                                   └──────────┬──────────┘
                                              │ Kafka: payment.initiated
                                              ▼
                                   ┌─────────────────────┐
                                   │ notification-service │
                                   │  (Kafka consumer)   │
                                   └─────────────────────┘
                                              │
                                   Kafka: payment.processed
                                   (+ .DLT dead-letter topics)
```

### Services

| Service | Port | Responsibility |
|---------|------|---------------|
| `payment-service` | 8081 | Accept payments, enforce idempotency, publish Kafka events |
| `notification-service` | 8083 | Consume events, dispatch notifications |
| Kafka UI | 8090 | Browse topics and messages locally |

---

## Key Engineering Patterns

### Idempotency
Every `POST /api/v1/payments` requires an `Idempotency-Key` header (UUID). Re-submitting the same key returns the original result without creating a duplicate — safe for client retries and network failures.

### Optimistic Locking
`Payment` entity uses JPA `@Version` to prevent lost updates under concurrent writes without holding long-lived DB locks.

### Event-Driven Flow
Payment lifecycle events are published to Kafka topics (`payment.initiated`, `payment.processed`). Consumers are decoupled and can be scaled independently.

### Retry + Dead-Letter Queue
Kafka consumers use `@RetryableTopic` with exponential backoff (1s → 2s → 4s). After 3 failed attempts, messages route to `.DLT` topics for ops review.

### Observability
All services expose `/actuator/health`, `/actuator/metrics`, and structured JSON logs with correlation IDs traceable across services.

---

## Tech Stack

| Layer | Technology |
|-------|-----------|
| Language | Java 17 |
| Framework | Spring Boot 3.2, Spring Cloud 2023 |
| Messaging | Apache Kafka (Confluent 7.6) |
| Database | PostgreSQL 16, Spring Data JPA, Flyway |
| Resilience | Resilience4j (circuit breaker) |
| Testing | JUnit 5, Mockito, Testcontainers |
| Containerisation | Docker, Docker Compose |

---

## Running Locally

### Prerequisites
- Docker + Docker Compose
- Java 17+
- Maven 3.9+

### Start infrastructure + services

```bash
# Start PostgreSQL, Kafka, Zookeeper, Kafka UI
docker-compose up -d postgres zookeeper kafka kafka-ui

# Build and run payment-service
cd payment-service
mvn spring-boot:run

# Build and run notification-service (separate terminal)
cd notification-service
mvn spring-boot:run
```

### Or run everything with Docker Compose

```bash
docker-compose up --build
```

### Kafka UI
Open http://localhost:8090 to browse topics and messages.

---

## API Usage

### Initiate a payment

```bash
curl -X POST http://localhost:8081/api/v1/payments \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: $(uuidgen)" \
  -d '{
    "sourceAccountId":      "a1b2c3d4-0000-0000-0000-000000000001",
    "destinationAccountId": "a1b2c3d4-0000-0000-0000-000000000002",
    "amount":               "150.00",
    "currency":             "GBP",
    "reference":            "INV-2026-001"
  }'
```

**Response (201 Created):**
```json
{
  "id": "...",
  "status": "PENDING",
  "amount": 150.00,
  "currency": "GBP",
  "createdAt": "2026-05-25T10:00:00Z"
}
```

### Get payment by ID

```bash
curl http://localhost:8081/api/v1/payments/{paymentId}
```

---

## Running Tests

```bash
# Unit tests (Mockito, no Docker required)
mvn test -pl payment-service

# Integration tests (spins up PostgreSQL + Kafka via Testcontainers)
mvn verify -pl payment-service
```

---

## Project Structure

```
payment-microservices/
├── common-lib/                 # Shared Kafka event DTOs and exceptions
│   └── src/main/java/com/modulr/common/
│       ├── events/             # PaymentInitiatedEvent, PaymentProcessedEvent
│       └── exceptions/         # DuplicatePaymentException, InsufficientFundsException
├── payment-service/            # Core payment processing service
│   └── src/main/java/com/modulr/paymentservice/
│       ├── controller/         # REST API + GlobalExceptionHandler
│       ├── domain/             # Payment entity (optimistic locking, status FSM)
│       ├── dto/                # Request/Response DTOs with Bean Validation
│       ├── kafka/              # PaymentEventPublisher
│       ├── repository/         # PaymentRepository (JPA + idempotency query)
│       ├── service/            # PaymentService (business logic)
│       └── config/             # KafkaConfig (topics, idempotent producer)
├── notification-service/       # Kafka consumer + notification dispatcher
│   └── src/main/java/com/modulr/notificationservice/
│       ├── consumer/           # PaymentEventConsumer (retry + DLT)
│       └── service/            # NotificationService
├── docker-compose.yml          # Full local stack
└── pom.xml                     # Multi-module Maven parent
```

---

## Roadmap / TODO

- [ ] `account-service` — balance management with Saga pattern for distributed transactions
- [ ] Transactional outbox pattern for guaranteed Kafka delivery
- [ ] `api-gateway` — Spring Cloud Gateway with rate limiting and JWT auth
- [ ] Prometheus + Grafana dashboard
- [ ] GitHub Actions CI pipeline

---

## Author

**Kamakhya Singh** — [github.com/Kamakhya-s](https://github.com/Kamakhya-s) | [LinkedIn](https://www.linkedin.com/in/kamakhya-singh-29559b2a1/)
