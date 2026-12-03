# Order Management Service (`ordermanagementservice`)

A Spring Boot microservice managing the complete order lifecycle in **MySQL 8.4** — synchronous upfront inventory reservation with automatic stock compensation, paginated order history, unique confirmation & shipment tracking numbers, delivery milestone updates, cancellations, and event-driven choreography via **Apache Kafka** with `paymentservice`, `usermanagementservice`, and `notificationservice`.

Built with **Java 21**, **Spring Boot 4.2.0**, **Spring Data JPA**, **MySQL 8.4**, and **Spring Kafka**.

---

## Table of Contents

- [Features](#features)
- [Tech Stack](#tech-stack)
- [Project Structure](#project-structure)
- [Database Schema](#database-schema)
- [Order Lifecycle & Saga Choreography](#order-lifecycle--saga-choreography)
- [Configuration & Environment Variables](#configuration--environment-variables)
- [Security & User Isolation](#security--user-isolation)
- [Running Locally](#running-locally)
- [API Endpoints Summary](#api-endpoints-summary)
- [cURL Examples](#curl-examples)
  - [Create Order & History (Authenticated)](#create-order--history-authenticated)
  - [Order Details, Confirmation & Tracking](#order-details-confirmation--tracking)
  - [Update Tracking & Cancel Order](#update-tracking--cancel-order)
- [Kafka Topics & Event Flows](#kafka-topics--event-flows)
- [Error Response Format](#error-response-format)

---

## Features

- **Upfront Inventory Reservation & Automatic Compensation**:
  - `ProductCatalogClient` synchronously reserves inventory via `POST /api/v1/products/{id}/stock/adjust` (`-quantity`) before finalizing order creation, rolling back earlier items on partial failure.
  - Restores reserved stock automatically (`+quantity`) if payment fails (`PAYMENT_FAILED`) or an order is cancelled (`CANCELLED`).
- **Asynchronous Saga Choreography**:
  - Emits `order.user.verification.requested` to `usermanagementservice` and `order.payment.requested` to `paymentservice` (when `requestPaymentProcessing=true`).
  - Consumes `payment.events` (`PAYMENT_CONFIRMED`, `PAYMENT_FAILED`, `PAYMENT_REFUNDED`) and `user.events` via `OrderKafkaConsumer` with idempotent event deduplication (`processed_kafka_events`).
  - Publishes order lifecycle state updates to `order.status.updated` for `notificationservice`.
- **Optimistic Locking & Atomic Verification Updates**:
  - `Order` uses JPA `@Version` for concurrency safety alongside an atomic query update for user-verification status so concurrent Kafka listeners (`payment.events` + `user.events`) never overwrite each other.
- **Full Shipment Tracking Timeline**:
  - Auto-generates unique `orderNumber` (`ORD-...`), `confirmationNumber`, and `trackingNumber`, plus an append-only `OrderTrackingEvent` history as orders transition across `PENDING_PAYMENT`, `CONFIRMED`, `PROCESSING`, `PACKED`, `SHIPPED`, `OUT_FOR_DELIVERY`, `DELIVERED`, `CANCELLED`, or `REFUNDED`.
- **Stateless Auth & User Isolation**: `ServiceJwtAuthFilter` validates HMAC-SHA256 JWT tokens (or `X-Internal-Service-Secret`) and enforces user ownership (`403 Forbidden` on mismatched `X-User-Id` / `userId` for non-admin tokens).

---

## Tech Stack

| Component | Technology |
|---|---|
| Language & Runtime | Java 21 |
| Framework | Spring Boot 4.2.0 (`spring-boot-starter-webmvc`, `data-jpa`, `kafka`, `validation`) |
| Primary Database | MySQL (`order_management` database via `com.mysql:mysql-connector-j`) |
| Messaging | Apache Kafka (5 domain topics) |
| HTTP Client | Spring `RestClient` (`ProductCatalogClient`) |
| Build Tool | Gradle (`./gradlew`) |
| Utilities | Lombok |

---

## Project Structure

```text
ordermanagementservice/
├── build.gradle
├── settings.gradle
├── gradlew
└── src/main/
    ├── java/com/hitesh/ordermanagementservice/
    │   ├── OrdermanagementserviceApplication.java
    │   ├── client/
    │   │   └── ProductCatalogClient.java
    │   ├── config/
    │   │   ├── KafkaTopicConfig.java
    │   │   └── OrderProperties.java
    │   ├── controller/
    │   │   └── OrderController.java
    │   ├── dto/
    │   │   ├── CancelOrderRequest.java
    │   │   ├── CreateOrderRequest.java
    │   │   ├── DeliveryAddressDto.java
    │   │   ├── OrderConfirmationResponse.java
    │   │   ├── OrderItemRequest.java
    │   │   ├── OrderItemResponse.java
    │   │   ├── OrderResponse.java
    │   │   ├── OrderTrackingResponse.java
    │   │   ├── PagedOrderHistoryResponse.java
    │   │   ├── TrackingEventResponse.java
    │   │   └── UpdateTrackingStatusRequest.java
    │   ├── exception/
    │   │   ├── ApiErrorResponse.java
    │   │   ├── GlobalExceptionHandler.java
    │   │   ├── InsufficientStockException.java
    │   │   ├── InvalidOrderStateException.java
    │   │   └── ResourceNotFoundException.java
    │   ├── kafka/
    │   │   ├── OrderEventProducer.java
    │   │   ├── OrderKafkaConsumer.java
    │   │   └── event/
    │   │       ├── OrderPaymentRequestedEvent.java
    │   │       ├── OrderStatusUpdatedEvent.java
    │   │       ├── PaymentEvent.java
    │   │       ├── UserEvent.java
    │   │       └── UserVerificationRequestedEvent.java
    │   ├── mapper/
    │   │   └── OrderMapper.java
    │   ├── model/
    │   │   ├── DeliveryAddress.java
    │   │   ├── Order.java
    │   │   ├── OrderItem.java
    │   │   ├── OrderStatus.java
    │   │   ├── OrderTrackingEvent.java
    │   │   ├── PaymentMethod.java
    │   │   ├── ProcessedKafkaEvent.java
    │   │   └── UserVerificationStatus.java
    │   ├── repository/
    │   │   ├── OrderRepository.java
    │   │   └── ProcessedKafkaEventRepository.java
    │   ├── security/
    │   │   └── ServiceJwtAuthFilter.java
    │   └── service/
    │       └── OrderService.java
    └── resources/
        └── application.properties
```

---

## Database Schema

Hibernate (`spring.jpa.hibernate.ddl-auto=update`) manages the `order_management` MySQL schema:

| Table | Purpose | Key Columns / Constraints |
|---|---|---|
| `orders` | Order aggregate root, pricing, payment refs, shipping & `@Version` | `id` (UUID PK), `order_number` (UQ), `confirmation_number` (UQ), `tracking_number` (UQ), `user_id` (IDX), `status` (IDX), `created_at` (IDX), embedded `DeliveryAddress` |
| `order_items` | Line items belonging to an order (`1:N`) | `id` (PK), `order_id` (FK -> `orders.id`), `product_id`, `sku`, `product_name`, `quantity`, `unit_price`, `line_total` |
| `order_tracking_events` | Chronological order tracking log (`1:N`) | `id` (PK), `order_id` (FK -> `orders.id`), `status`, `location`, `description`, `updated_by`, `event_timestamp` |
| `processed_kafka_events` | Idempotent Kafka event deduplication ledger | `event_id` (PK), `topic`, `processed_at` |

---

## Order Lifecycle & Saga Choreography

`OrderStatus` values:
`PENDING_PAYMENT`, `PAYMENT_FAILED`, `CONFIRMED`, `PROCESSING`, `PACKED`, `SHIPPED`, `OUT_FOR_DELIVERY`, `DELIVERED`, `CANCELLED`, `REFUNDED`.

1. **Order Creation (`POST /api/v1/orders`)**:
   - Reserves stock synchronously in `productcatalougeservice`.
   - Saves the `Order` (`PENDING_PAYMENT` when `requestPaymentProcessing=true`, or `CONFIRMED` for direct/COD orders) along with initial `OrderTrackingEvent`.
   - Publishes `UserVerificationRequestedEvent` to `order.user.verification.requested`.
   - Publishes `OrderPaymentRequestedEvent` to `order.payment.requested` (when payment processing is requested).
2. **Async Confirmation / Compensation**:
   - Receiving `PAYMENT_CONFIRMED` sets status to `CONFIRMED`, records `paymentTransactionId` & `paymentReceiptNumber`, and emits `order.status.updated`.
   - Receiving `PAYMENT_FAILED` transitions to `PAYMENT_FAILED` and restores stock in `productcatalougeservice`.
3. **Fulfillment & Delivery**:
   - `PATCH /api/v1/orders/{orderNumber}/tracking` advances the order through `PROCESSING` -> `PACKED` -> `SHIPPED` -> `OUT_FOR_DELIVERY` -> `DELIVERED`, appending tracking milestones and publishing `order.status.updated`.
4. **Cancellation (`POST /api/v1/orders/{orderNumber}/cancel`)**:
   - Transitions eligible orders to `CANCELLED`, releases reserved stock back to `productcatalougeservice`, and publishes `order.status.updated`.

---

## Configuration & Environment Variables

Configured in `src/main/resources/application.properties`:

| Environment Variable | Property | Default | Description |
|---|---|---|---|
| `SERVER_PORT` | `server.port` | `8085` | Service HTTP port |
| `DB_URL` | `spring.datasource.url` | `jdbc:mysql://localhost:3306/order_management?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC` | MySQL JDBC connection URL |
| `DB_USERNAME` | `spring.datasource.username` | `root` | Database username |
| `DB_PASSWORD` | `spring.datasource.password` | `rootpassword` | Database password |
| `JPA_DDL_AUTO` | `spring.jpa.hibernate.ddl-auto` | `update` | Hibernate DDL strategy |
| `KAFKA_BOOTSTRAP_SERVERS` | `spring.kafka.bootstrap-servers` | `localhost:9092` | Kafka broker address(es) |
| `KAFKA_CONSUMER_GROUP_ID` | `spring.kafka.consumer.group-id` | `order-management-group` | Kafka consumer group ID |
| `TOPIC_ORDER_PAYMENT_REQUESTED` | `app.kafka.topics.payment-requested` | `order.payment.requested` | Published payment request topic |
| `TOPIC_PAYMENT_EVENTS` | `app.kafka.topics.payment-events` | `payment.events` | Consumed payment result topic |
| `TOPIC_ORDER_STATUS_UPDATED` | `app.kafka.topics.order-status-updated` | `order.status.updated` | Published status notification topic |
| `TOPIC_USER_VERIFICATION_REQUESTED` | `app.kafka.topics.user-verification-requested` | `order.user.verification.requested` | Published user verification request topic |
| `TOPIC_USER_EVENTS` | `app.kafka.topics.user-events` | `user.events` | Consumed user verification result topic |
| `ORDER_ESTIMATED_DELIVERY_DAYS` | `app.order.estimated-delivery-days` | `5` | Default estimated delivery window in days |
| `ORDER_DEFAULT_CARRIER` | `app.order.default-carrier` | `MockExpress Logistics` | Default shipping carrier name |
| `ORDER_DEFAULT_CURRENCY` | `app.order.default-currency` | `USD` | Default currency |
| `PRODUCT_CATALOG_BASE_URL` | `app.product-catalog.base-url` | `http://localhost:8082` | Product Catalog Service URL |
| `SECURITY_REQUIRE_AUTH` | `app.security.require-auth` | `true` | Enforce JWT / internal secret auth |
| `JWT_SECRET` | `app.security.jwt-secret` | `scaler-ecomm-super-secret-jwt-key-2026` | HMAC-SHA256 JWT secret |
| `INTERNAL_SERVICE_SECRET` | `app.security.internal-service-secret` | `scaler-ecomm-internal-secret-2026` | Shared internal service header secret |

---

## Security & User Isolation

`ServiceJwtAuthFilter` protects every endpoint (`OPTIONS /**` is permitted for CORS preflight):

- Provide **either** `Authorization: Bearer <HS256_JWT>` (verified against `JWT_SECRET` and `exp`, plus `sub`/`email` check against `X-User-Id` or `userId` query param for non-admin callers)
- **OR** `X-Internal-Service-Secret: scaler-ecomm-internal-secret-2026`.

Unauthorized calls receive `401 Unauthorized`; cross-user access attempts receive `403 Forbidden`.

---

## Running Locally

### Prerequisites

- **Java 21**
- **MySQL 8.x** running on `localhost:3306` (`order_management` created automatically)
- **Apache Kafka** running on `localhost:9092`
- **Dependent Services** (for stock reservation and payment/user choreography):
  - `productcatalougeservice` (`http://localhost:8082`)
  - `paymentservice` (`http://localhost:8084`)
  - `usermanagementservice` (`http://localhost:8083`)

### Start MySQL (Example via Docker)

```bash
docker run -d --name order-mysql \
  -e MYSQL_ROOT_PASSWORD=rootpassword \
  -e MYSQL_DATABASE=order_management \
  -p 3306:3306 \
  mysql:8.4
```

### Build & Run

```bash
# Build executable JAR
./gradlew clean bootJar

# Run service on port 8085
./gradlew bootRun
```

---

## API Endpoints Summary

| Method | Path | Auth | Description |
|---|---|---|---|
| `POST` | `/api/v1/orders` | Required | Create order, reserve stock, emit payment & verification events |
| `GET` | `/api/v1/orders` | Required | Paginated order history filtered by `userId` and optional `status` |
| `GET` | `/api/v1/orders/{orderNumber}` | Required | Get order details by `orderNumber` |
| `GET` | `/api/v1/orders/id/{orderId}` | Required | Get order details by UUID `orderId` |
| `GET` | `/api/v1/orders/{orderNumber}/confirmation` | Required | Get order confirmation summary |
| `GET` | `/api/v1/orders/{orderNumber}/tracking` | Required | Get shipment tracking timeline by `orderNumber` |
| `GET` | `/api/v1/orders/tracking/{trackingNumber}` | Required | Get shipment tracking timeline by `trackingNumber` |
| `PATCH` | `/api/v1/orders/{orderNumber}/tracking` | Required | Advance order tracking status / carrier / ETA |
| `POST` | `/api/v1/orders/{orderNumber}/cancel` | Required | Cancel order and restore reserved catalog stock |

---

## cURL Examples

Set shared variables before running examples:

```bash
BASE_URL="http://localhost:8085"
USER_ID="user-123"
INTERNAL_SECRET="scaler-ecomm-internal-secret-2026"
```

### Create Order & History (Authenticated)

#### 1. Create an Order
```bash
curl -i -X POST "${BASE_URL}/api/v1/orders" \
  -H "Content-Type: application/json" \
  -H "X-Internal-Service-Secret: ${INTERNAL_SECRET}" \
  -H "X-User-Id: ${USER_ID}" \
  -d '{
    "userId": "user-123",
    "userEmail": "hitesh@example.com",
    "items": [
      {
        "productId": "1",
        "sku": "AUD-WH1000-01",
        "productName": "Aura ANC Wireless Headphones",
        "quantity": 1,
        "unitPrice": 299.99,
        "originalUnitPrice": 349.99
      }
    ],
    "deliveryAddress": {
      "fullName": "Hitesh Jha",
      "phoneNumber": "+919876543210",
      "email": "hitesh@example.com",
      "addressLine1": "221B Residency Road",
      "city": "Bengaluru",
      "state": "Karnataka",
      "postalCode": "560025",
      "country": "India"
    },
    "paymentMethod": "CREDIT_CARD",
    "paymentInstrument": {
      "cardLast4": "4242",
      "cardHolderName": "Hitesh Jha",
      "cardBrand": "VISA",
      "expiryMonth": 12,
      "expiryYear": 2028,
      "preferredGateway": "MOCK_STRIPE",
      "simulateFailure": false
    },
    "shippingFee": 0.00,
    "taxAmount": 24.00,
    "discountTotal": 50.00,
    "currency": "USD",
    "orderNotes": "Deliver during weekday hours",
    "requestPaymentProcessing": true
  }'
```

#### 2. Paginated Order History for a User (Optional Status Filter)
```bash
# All orders
curl -sS "${BASE_URL}/api/v1/orders?userId=${USER_ID}&page=0&size=10" \
  -H "X-Internal-Service-Secret: ${INTERNAL_SECRET}"

# Filter by status
curl -sS "${BASE_URL}/api/v1/orders?userId=${USER_ID}&status=CONFIRMED&page=0&size=10" \
  -H "X-Internal-Service-Secret: ${INTERNAL_SECRET}"
```

---

### Order Details, Confirmation & Tracking

#### 3. Get Order by Order Number or UUID
```bash
ORDER_NUMBER="ORD-20261203-ABC123"

curl -sS "${BASE_URL}/api/v1/orders/${ORDER_NUMBER}" \
  -H "X-Internal-Service-Secret: ${INTERNAL_SECRET}"

curl -sS "${BASE_URL}/api/v1/orders/id/<ORDER_UUID>" \
  -H "X-Internal-Service-Secret: ${INTERNAL_SECRET}"
```

#### 4. Get Order Confirmation Summary
```bash
curl -sS "${BASE_URL}/api/v1/orders/${ORDER_NUMBER}/confirmation" \
  -H "X-Internal-Service-Secret: ${INTERNAL_SECRET}"
```

#### 5. Get Order Tracking by Order Number or Tracking Number
```bash
curl -sS "${BASE_URL}/api/v1/orders/${ORDER_NUMBER}/tracking" \
  -H "X-Internal-Service-Secret: ${INTERNAL_SECRET}"

curl -sS "${BASE_URL}/api/v1/orders/tracking/TRK-XXXXXXXX" \
  -H "X-Internal-Service-Secret: ${INTERNAL_SECRET}"
```

---

### Update Tracking & Cancel Order

#### 6. Update Tracking Status (`SHIPPED` -> `OUT_FOR_DELIVERY` -> `DELIVERED`)
```bash
curl -sS -X PATCH "${BASE_URL}/api/v1/orders/${ORDER_NUMBER}/tracking" \
  -H "Content-Type: application/json" \
  -H "X-Internal-Service-Secret: ${INTERNAL_SECRET}" \
  -d '{
    "status": "SHIPPED",
    "location": "Bengaluru Hub",
    "description": "Package departed Bengaluru fulfillment center",
    "carrier": "MockExpress Logistics",
    "updatedBy": "warehouse-ops"
  }'

curl -sS -X PATCH "${BASE_URL}/api/v1/orders/${ORDER_NUMBER}/tracking" \
  -H "Content-Type: application/json" \
  -H "X-Internal-Service-Secret: ${INTERNAL_SECRET}" \
  -d '{
    "status": "DELIVERED",
    "location": "Bengaluru - Customer Address",
    "description": "Delivered and signed at reception",
    "updatedBy": "delivery-agent"
  }'
```

#### 7. Cancel an Order
Restores reserved stock in `productcatalougeservice` and emits `order.status.updated`.

```bash
curl -sS -X POST "${BASE_URL}/api/v1/orders/${ORDER_NUMBER}/cancel" \
  -H "Content-Type: application/json" \
  -H "X-Internal-Service-Secret: ${INTERNAL_SECRET}" \
  -d '{
    "reason": "Ordered wrong color variant",
    "cancelledBy": "user-123"
  }'
```

---

## Kafka Topics & Event Flows

| Direction | Topic | Event Purpose |
|---|---|---|
| Published | `order.payment.requested` | Triggers asynchronous payment processing in `paymentservice` |
| Published | `order.user.verification.requested` | Requests user verification lookup from `usermanagementservice` |
| Published | `order.status.updated` | Notifies `notificationservice` on confirmation, shipping, delivery, cancellation, or failure |
| Consumed | `payment.events` | Confirms order on `PAYMENT_CONFIRMED`, cancels/restocks on `PAYMENT_FAILED`, marks `REFUNDED` on `PAYMENT_REFUNDED` |
| Consumed | `user.events` | Updates `userVerified` and `userVerificationStatus` atomically |

---

## Error Response Format

| HTTP Status | Trigger |
|---|---|
| `400 Bad Request` | Bean validation failures (`fieldErrors` populated), malformed JSON payload, or `IllegalArgumentException` |
| `401 Unauthorized` | Missing/expired Bearer JWT and missing `X-Internal-Service-Secret` |
| `403 Forbidden` | Non-admin user requesting another user's orders |
| `404 Not Found` | Order number, UUID, or tracking number not found |
| `409 Conflict` | `InvalidOrderStateException` (invalid transition/cancellation) or `InsufficientStockException` |
