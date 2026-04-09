# Notification Platform

An event-driven notification platform built with Java 17, Spring Boot 3, RabbitMQ, and MySQL.
The system reacts to domain events (user registration, password changes) and asynchronously
delivers notifications via email and webhooks.

---

## Architecture Overview

```
┌─────────────────────────────────────────────────────────────────────┐
│                        CLIENT (HTTP)                                │
└──────────────────────────┬──────────────────────────────────────────┘
                           │ REST
          ┌────────────────▼────────────────┐
          │          MAIN API :8080          │
          │  ┌──────────┐  ┌─────────────┐  │
          │  │Auth/JWT  │  │User Service │  │
          │  └──────────┘  └─────────────┘  │
          │  ┌──────────────────────────┐   │
          │  │    EventPublisher        │   │
          └──┤  (async, post-commit)    ├───┘
             └──────────┬───────────────┘
                        │ AMQP publish
           ┌────────────▼────────────────┐
           │        RabbitMQ             │
           │  Exchange: platform.events  │
           │  (topic, durable)           │
           │                             │
           │  ┌──────────────────────┐   │
           │  │ notifications.email  │   │
           │  │ notifications.webhook│   │
           │  │ notifications.dlq    │   │
           └──┴────────┬─────────────┴───┘
                       │ AMQP consume (manual ACK)
          ┌────────────▼─────────────────────┐
          │    NOTIFICATION SERVICE :8081     │
          │  ┌────────────┐ ┌─────────────┐  │
          │  │EmailChannel│ │WebhookChannel│  │
          │  └────────────┘ └─────────────┘  │
          │  ┌────────────────────────────┐   │
          │  │  NotificationProcessor     │   │
          │  │  (status + retry logic)    │   │
          └──┴────────────────────────────┴───┘
                       │
          ┌────────────▼──────────┐
          │    MySQL (shared DB)  │
          │  users / roles        │
          │  notifications        │
          │  webhook_subscriptions│
          │  webhook_delivery_logs│
          └───────────────────────┘
```

### Design Decisions

| Decision | Rationale |
|---|---|
| **Modular Monolith** for main-api | Clear package boundaries without the operational overhead of micro-services for a single bounded context |
| **Topic Exchange** in RabbitMQ | Routing by pattern (`user.#`) allows new event types to be consumed without reconfiguring the exchange |
| **Manual ACK** on consumers | Prevents message loss on crash; failed messages route to DLQ for investigation |
| **DLQ per queue** | Unprocessable messages are preserved for replay or manual intervention instead of being silently dropped |
| **Spring Retry** on channels | Transient SMTP/HTTP failures are retried with exponential back-off before the message is nacked |
| **Outbox pattern note** | `EventPublisher` is `@Async` to avoid blocking the transaction. For true at-least-once delivery, replace with a transactional outbox table polled by a scheduler |
| **RFC 7807 Problem Details** | Standardised error responses across both services via Spring 6 `ProblemDetail` |
| **MapStruct** for mapping | Compile-time mappers eliminate reflection overhead and catch mapping errors early |
| **HMAC-SHA256 signing** | Webhook payloads are signed with a per-subscription secret so consumers can verify authenticity |
| **Shared DB, separate schemas** | Simpler operations for a small platform; migrate to separate DBs if services need independent scaling |

---

## Project Structure

```
notification-platform/
├── main-api/                          # Spring Boot service — auth, users, event publishing
│   └── src/main/java/com/platform/api/
│       ├── config/                    # Security, RabbitMQ, OpenAPI, JPA auditing
│       ├── domain/
│       │   ├── user/                  # User entity + repository
│       │   ├── role/                  # Role entity + repository
│       │   └── event/                 # Domain events (UserRegisteredEvent, PasswordChangedEvent)
│       ├── application/
│       │   ├── auth/                  # AuthService + DTOs
│       │   └── user/                  # UserService + mapper + DTOs
│       ├── infrastructure/
│       │   ├── messaging/             # EventPublisher
│       │   └── exception/             # Custom exceptions
│       ├── security/                  # JwtService + JwtAuthenticationFilter
│       └── web/
│           ├── controller/            # AuthController, UserController, AdminController
│           └── advice/                # GlobalExceptionHandler
│
├── notification-service/              # Spring Boot service — async consumer + delivery
│   └── src/main/java/com/platform/notification/
│       ├── config/                    # RabbitMQ (queues/bindings/DLQ), AppConfig
│       ├── domain/
│       │   ├── notification/          # Notification entity + repository + enums
│       │   └── webhook/               # WebhookSubscription + DeliveryLog + repositories
│       ├── application/
│       │   ├── notification/          # NotificationProcessor, NotificationQueryService
│       │   └── webhook/               # WebhookSubscriptionService
│       ├── infrastructure/
│       │   ├── messaging/             # NotificationEventListener, NotificationScheduler
│       │   └── channel/
│       │       ├── email/             # EmailChannel (Spring Mail + retry)
│       │       └── webhook/           # WebhookChannel (RestTemplate + HMAC + delivery log)
│       └── web/
│           ├── controller/            # NotificationController, WebhookSubscriptionController
│           └── advice/                # GlobalExceptionHandler
│
└── docker-compose.yml                 # Full stack: mysql + rabbitmq + both services
```

---

## Prerequisites

- Docker ≥ 24 and Docker Compose ≥ 2
- Java 17+ and Maven 3.9+ (only needed for local dev without Docker)
- A Mailtrap account (free) for email testing → https://mailtrap.io

---

## Running with Docker

### 1. Configure secrets

```bash
cd notification-platform
cp .env.example .env
# Edit .env — add your Mailtrap credentials and a strong JWT secret
```

### 2. Start the stack

```bash
docker-compose up --build
```

| Service | URL |
|---|---|
| Main API | http://localhost:8080 |
| Main API Swagger | http://localhost:8080/swagger-ui.html |
| Notification Service | http://localhost:8081 |
| Notification Service Swagger | http://localhost:8081/swagger-ui.html |
| RabbitMQ Management UI | http://localhost:15672 (guest / guest) |

### 3. Run tests

```bash
# Main API
cd main-api && mvn test

# Notification Service
cd notification-service && mvn test
```

---

## Example Requests

### Register a user (triggers UserRegisteredEvent → email notification)

```bash
curl -X POST http://localhost:8080/api/v1/auth/register \
  -H "Content-Type: application/json" \
  -d '{
    "email": "alice@example.com",
    "password": "securepass123",
    "firstName": "Alice",
    "lastName": "Smith"
  }'
```

Response:
```json
{
  "accessToken": "<jwt>",
  "refreshToken": "<jwt>",
  "tokenType": "Bearer",
  "expiresIn": 86400000
}
```

### Login

```bash
curl -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{ "email": "alice@example.com", "password": "securepass123" }'
```

### Get current user profile

```bash
curl http://localhost:8080/api/v1/users/me \
  -H "Authorization: Bearer <accessToken>"
```

### Change password (triggers PasswordChangedEvent → email notification)

```bash
curl -X PATCH http://localhost:8080/api/v1/users/me/password \
  -H "Authorization: Bearer <accessToken>" \
  -H "Content-Type: application/json" \
  -d '{ "currentPassword": "securepass123", "newPassword": "newpassword456" }'
```

### Register a webhook subscription

```bash
curl -X POST "http://localhost:8081/api/v1/webhooks?userId=1" \
  -H "Content-Type: application/json" \
  -d '{
    "url": "https://your-server.example.com/webhooks/platform",
    "secret": "my-hmac-secret",
    "eventTypes": ["UserRegisteredEvent", "PasswordChangedEvent"]
  }'
```

### Query notifications

```bash
# All notifications
curl http://localhost:8081/api/v1/notifications

# By status
curl http://localhost:8081/api/v1/notifications/status/FAILED

# By type
curl http://localhost:8081/api/v1/notifications/type/EMAIL
```

### Assign admin role (requires ADMIN token)

```bash
curl -X POST http://localhost:8080/api/v1/admin/users/1/roles \
  -H "Authorization: Bearer <adminToken>" \
  -H "Content-Type: application/json" \
  -d '{ "roleName": "ROLE_ADMIN" }'
```

---

## Event Flow

```
1. Client calls POST /api/v1/auth/register
2. AuthService creates User, saves to DB (transaction)
3. EventPublisher.publish("user.registered", UserRegisteredEvent) — async
4. RabbitMQ receives message on platform.events exchange
5. Exchange routes to notifications.email AND notifications.webhook queues
6. NotificationEventListener.onEmailNotification() picks up message, manual ACK
7. NotificationProcessor.processEmailEvent() creates Notification(PENDING)
8. EmailChannel.send() sends via SMTP — retries up to 3× on failure
9. Notification status updated to SENT or PENDING (for scheduler retry)
10. Parallel: onWebhookNotification() fans out to all matching subscriptions
11. WebhookChannel.deliver() POSTs with HMAC signature — delivery logged
```

---

## Retry Strategy

| Layer | Mechanism | Config |
|---|---|---|
| SMTP channel | `@Retryable` (Spring Retry) | 3 attempts, 2s delay, 2× multiplier |
| Webhook channel | `@Retryable` (Spring Retry) | 3 attempts, 3s delay, 2× multiplier |
| Persistent retry | `NotificationScheduler` polls PENDING notifications | Every 5 min (configurable) |
| Hard failure | After `app.notification.max-retries` attempts | Status → FAILED, message preserved |
| Unprocessable | RabbitMQ DLQ (`notifications.dlq`) | Manual replay via Management UI |

---

## Security

- **JWT** (HS256) — access token (24h) + refresh token (7d)
- **BCrypt** password hashing (strength 10)
- **Role-based access** — `ROLE_USER` / `ROLE_ADMIN` enforced by Spring Security
- **Input validation** — Bean Validation on all DTOs, global handler returns 400
- **No entity exposure** — all responses use DTOs mapped via MapStruct
- **Webhook signatures** — HMAC-SHA256, `X-Platform-Signature: sha256=<base64>`

---

## Production Hardening Checklist

- [ ] Replace async `EventPublisher` with a transactional **outbox table** for guaranteed delivery
- [ ] Externalise secrets to Vault / AWS Secrets Manager (never commit JWT_SECRET)
- [ ] Add rate limiting (Spring Cloud Gateway or Bucket4j) on auth endpoints
- [ ] Enable HTTPS / TLS termination at the load balancer
- [ ] Add distributed tracing (Micrometer + Zipkin / OTEL)
- [ ] Add structured JSON logging (Logback + logstash-logback-encoder)
- [ ] Set up Prometheus metrics scraping via `/actuator/prometheus`
- [ ] Configure RabbitMQ clustering / quorum queues for HA
- [ ] Add readiness probe that checks DB + RabbitMQ connectivity
