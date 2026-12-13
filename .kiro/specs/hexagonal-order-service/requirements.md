# Requirements — Hexagonal Order Service

## Overview

Implement the order lifecycle management service (`order-api`) following Hexagonal Architecture (Ports and Adapters).
The project already has the package structure in place and the `Money.java` Value Object. The implementation must fill
all remaining layers: domain, ports, application service, persistence and event adapters, REST adapter, and
bean composition configuration.

**Tech stack:** Java 25, Spring Boot 4.2, Gradle (Kotlin DSL), Spring Data JPA, H2 in-memory.  
**Base package:** `com.par.order.api`

> **Naming convention:** all class names, method names, field names, and identifiers must be in **English**.

---

## Functional Requirements

### FR-01 — Create Order
- **Given** a non-null, non-blank `customerId`,
- **When** `POST /api/orders` is called,
- **Then** an order must be created with status `DRAFT`, a generated UUID, and a total calculated from the provided items (zero if no items are sent).
- Items are optional. When provided, each item must have a non-blank `productId`, a positive `quantity`, and a positive `unitPrice`.

### FR-02 — Add Item to Order
- The order must be in `DRAFT` status.
- `quantity` and `unitPrice` must be positive.
- The order total must be recalculated automatically.

### FR-03 — Confirm Order
- **Given** an existing order,
- **When** `POST /api/orders/{id}/confirm` is called,
- **Then** the order must transition to `CONFIRMED` and an event must be published.
- **Rule:** the order must have at least one item; otherwise return HTTP 422.

### FR-04 — Get Order
- **Given** a valid UUID,
- **When** `GET /api/orders/{id}` is called,
- **Then** return full details: `orderId`, `customerId`, `status`, `total`, and the item list with each item's `subtotal`.
- A non-existent order must return HTTP 422 with an error message.

### FR-05 — Cancel Order
- Only orders in `DRAFT` may be cancelled.
- Result: status `CANCELLED`.

---

## Non-Functional Requirements

### NFR-01 — Domain Isolation
The domain layer (`domain/model` and `application/port`) must not import any Spring, Jakarta Persistence,
HTTP, or infrastructure class. This must be enforceable by ArchUnit architecture tests.

### NFR-02 — Application Isolation
The application service must not import infrastructure classes, Spring, or Jakarta Persistence.
It must depend only on port interfaces.

### NFR-03 — Model Separation
The JPA entity must be a class separate from the domain aggregate. The JPA adapter is responsible for converting
between the two models.

### NFR-04 — DTO Separation
REST request/response objects are DTOs kept inside the web adapter. Changing the HTTP contract must not require
changes to the domain.

### NFR-05 — Consistent Error Responses
The API must return `ProblemDetail` (RFC 7807) for all errors, with `title`, `status`, and `detail` populated.

### NFR-06 — Green Build
The project must compile without errors and all tests must pass with `./gradlew test`.

### NFR-07 — English Naming
All identifiers (classes, methods, fields, variables, constants, packages) must be in English.
No Portuguese words in source code.

---

## Business Rules

| Action       | Rule                                                            | Expected Result                      |
|--------------|-----------------------------------------------------------------|--------------------------------------|
| Create order | `customerId` required; items validated when provided           | Order in `DRAFT`                     |
| Add item     | Only in `DRAFT`; `quantity` and `unitPrice` must be positive   | Total recalculated                   |
| Confirm      | Order must have at least one item                              | Status `CONFIRMED` + event published |
| Get          | Order must exist                                               | Full details with totals             |
| Cancel       | Only `DRAFT` orders can be cancelled                           | Status `CANCELLED`                   |

After `CONFIRMED` or `CANCELLED`, the order cannot be modified.

---

## Expected Endpoints

| Method | Endpoint                      | Description   | Success     |
|--------|-------------------------------|---------------|-------------|
| POST   | `/api/orders`                 | Create order  | 201 Created |
| POST   | `/api/orders/{id}/confirm`    | Confirm order | 200 OK      |
| GET    | `/api/orders/{id}`            | Get order     | 200 OK      |
