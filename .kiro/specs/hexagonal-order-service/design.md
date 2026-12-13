# Design — Hexagonal Order Service

## 1. Architectural Overview

The system follows Hexagonal Architecture (Ports and Adapters). The core (domain + application) has no knowledge of
the adapters. Infrastructure knows the ports and provides the concrete implementations.

```
┌──────────────────────────────────────────────────────────────────────────┐
│   INBOUND ADAPTERS              CORE                 OUTBOUND ADAPTERS   │
│                                                                           │
│  OrderController (REST) ──►  Input Ports       Output Ports  ──►  JPA   │
│                               Use Cases          (interfaces) ──►  Log   │
│                               Domain Aggregate                            │
└──────────────────────────────────────────────────────────────────────────┘
```

**Dependency rule:** arrows always point inward. The domain does not import Spring, JPA, or HTTP.

**Naming convention:** all identifiers (class names, method names, field names, record components) must be in **English**.

---

## 2. Build Configuration

**Tool:** Gradle with Kotlin DSL (`build.gradle.kts`)  
**Java version:** 25  
**Spring Boot:** 4.2.0  

Relevant `build.gradle.kts` snippet:

```kotlin
plugins {
    java
    id("org.springframework.boot") version "4.2.0"
    id("io.spring.dependency-management") version "1.1.7"
    id("com.diffplug.spotless") version "7.2.1"
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    runtimeOnly("com.h2database:h2")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("com.tngtech.archunit:archunit-junit5:1.4.1")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
```

Java sources use Google Java Format through Spotless. Run `./gradlew spotlessApply` to format them and
`./gradlew spotlessCheck` to verify formatting; the check is included in Gradle's `check` lifecycle.

> The existing `build.gradle.kts` uses non-standard starter names (`spring-boot-h2console`,
> `spring-boot-starter-data-jpa-test`, etc.). Task 1 corrects these to their canonical names and adds the ArchUnit
> dependency.

---

## 3. Package Structure

```
com.par.order.api
├── OrderApiApplication.java                       (existing)
│
├── domain/
│   └── model/
│       ├── Money.java                             (existing — Value Object)
│       ├── OrderItem.java                         (Value Object)
│       ├── Order.java                             (Aggregate Root)
│       └── DomainRuleException.java               (domain exception)
│
├── application/
│   ├── port/
│   │   ├── in/
│   │   │   ├── CreateOrderUseCase.java            (input port)
│   │   │   ├── ConfirmOrderUseCase.java           (input port)
│   │   │   └── GetOrderUseCase.java               (input port)
│   │   └── out/
│   │       ├── OrderRepositoryPort.java           (output port)
│   │       └── OrderEventPort.java                (output port)
│   └── OrderApplicationService.java              (implements the 3 input ports)
│
└── infrastructure/
    └── adapter/
        ├── config/
        │   └── OrderConfig.java                   (Spring bean composition)
        ├── in/
        │   └── web/
        │       ├── OrderController.java
        │       └── RestExceptionHandler.java
        └── out/
            ├── persistence/
            │   ├── OrderJpaEntity.java
            │   ├── OrderItemJpaEntity.java
            │   ├── SpringDataOrderRepository.java
            │   └── OrderJpaAdapter.java
            └── event/
                └── LogOrderEventAdapter.java
```

---

## 4. Domain Layer

### 4.1 Money (existing)
Immutable Value Object with `BigDecimal value`. Methods: `zero()`, `sum(Money)`, `multiply(int)`.
Scale normalised to 2 decimal places. Negative values are rejected in the compact constructor.

### 4.2 OrderItem
Immutable Value Object implemented as a `record`.

| Field        | Type     | Validation                                    |
|--------------|----------|-----------------------------------------------|
| `productId`  | `String` | Non-null, non-blank                           |
| `quantity`   | `int`    | Positive (> 0)                                |
| `unitPrice`  | `Money`  | Non-null; `value` > 0                         |

Derived method: `subtotal()` → `unitPrice.multiply(quantity)`.

### 4.3 DomainRuleException
Simple `RuntimeException`. Used to signal invariant violations inside the domain.

```java
public class DomainRuleException extends RuntimeException {
    public DomainRuleException(String message) { super(message); }
}
```

### 4.4 Order (Aggregate Root)

**State machine:**
```
DRAFT ──► CONFIRMED
DRAFT ──► CANCELLED
```

**Fields:**

| Field        | Type              | Notes                                       |
|--------------|-------------------|---------------------------------------------|
| `id`         | `UUID`            | Final; generated inside `create()`          |
| `customerId` | `String`          | Final; required                             |
| `items`      | `List<OrderItem>` | Internally protected; returned as immutable copy |
| `status`     | `Order.Status`    | Mutable; controls transitions               |

**Factory methods:**
- `Order.create(String customerId)` — new order in `DRAFT` with a random UUID.
- `Order.restore(UUID id, String customerId, List<OrderItem> items, Status status)` — rebuilds from persistence without re-running creation rules.

**Behaviour:**

| Method                                              | Guard                   | Effect                                       |
|-----------------------------------------------------|-------------------------|----------------------------------------------|
| `addItem(String productId, int quantity, Money unitPrice)` | Only in `DRAFT`   | Appends a new `OrderItem`                    |
| `removeItem(String productId)`                      | Only in `DRAFT`         | Removes item; throws if not found            |
| `confirm()`                                         | Only in `DRAFT`, ≥1 item| Sets status to `CONFIRMED`                   |
| `cancel()`                                          | Only in `DRAFT`         | Sets status to `CANCELLED`                   |
| `calculateTotal()`                                  | —                       | Sum of all item subtotals; never stored      |
| `getItems()`                                        | —                       | Returns `List.copyOf(items)`                 |

**Domain error messages (English):**

| Situation                            | Message                                    |
|--------------------------------------|--------------------------------------------|
| Non-draft modification attempt       | `"Only DRAFT orders can be modified"`      |
| Confirm with no items                | `"Cannot confirm an order with no items"`  |
| Remove item not in order             | `"Product not found in order: {productId}"`|
| Null or blank `customerId`           | `"Customer is required"`                   |

---

## 5. Ports (Contracts)

### 5.1 Input Ports

**CreateOrderUseCase**
```java
public interface CreateOrderUseCase {
    record ItemCommand(String productId, int quantity, BigDecimal unitPrice) {}
    record Command(String customerId, List<ItemCommand> items) {}
    record Result(UUID orderId, String status, BigDecimal total) {}
    Result execute(Command command);
}
```

**ConfirmOrderUseCase**
```java
public interface ConfirmOrderUseCase {
    record Result(UUID orderId, String status, BigDecimal total) {}
    Result execute(UUID orderId);
}
```

**GetOrderUseCase**
```java
public interface GetOrderUseCase {
    record ItemResult(String productId, int quantity, BigDecimal unitPrice, BigDecimal subtotal) {}
    record Result(UUID orderId, String customerId, String status, BigDecimal total, List<ItemResult> items) {}
    Result execute(UUID orderId);
}
```

### 5.2 Output Ports

**OrderRepositoryPort**
```java
public interface OrderRepositoryPort {
    Order save(Order order);
    Optional<Order> findById(UUID id);
}
```

**OrderEventPort**
```java
public interface OrderEventPort {
    void publishOrderConfirmed(Order order);
}
```

---

## 6. Application Service

`OrderApplicationService` implements `CreateOrderUseCase`, `ConfirmOrderUseCase`, and `GetOrderUseCase`.

Receives `OrderRepositoryPort` and `OrderEventPort` via constructor (manual injection; no `@Service` or `@Transactional`).

**Create flow:**
1. Validate the command (non-null).
2. Call `Order.create(customerId)`.
3. Add items via `order.addItem(...)`.
4. Call `repositoryPort.save(order)`.
5. Return `Result` with id, status, and total.

**Confirm flow:**
1. Load order via `repositoryPort.findById(id)` — throw `DomainRuleException("Order not found: {id}")` if absent.
2. Call `order.confirm()`.
3. Persist the updated order.
4. Call `eventPort.publishOrderConfirmed(order)`.
5. Return `Result`.

**Get flow:**
1. Load order — throw `DomainRuleException("Order not found: {id}")` if absent.
2. Project data into `Result`.

---

## 7. Outbound Adapters

### 7.1 JPA Entities

**OrderJpaEntity** (`@Entity`, table `orders`)

| Column        | Type              | JPA annotations                             |
|---------------|-------------------|---------------------------------------------|
| `id`          | UUID              | `@Id`, `@Column(updatable=false)`           |
| `customer_id` | String            | `@Column(nullable=false)`                   |
| `status`      | `Order.Status`    | `@Enumerated(EnumType.STRING)`              |
| `items`       | (relationship)    | `@OneToMany(cascade=ALL, orphanRemoval=true)` + `@JoinColumn(name="order_id")` |

**OrderItemJpaEntity** (`@Entity`, table `order_items`)

| Column        | Type       | JPA annotations                                     |
|---------------|------------|-----------------------------------------------------|
| `id`          | Long       | `@Id`, `@GeneratedValue(strategy=IDENTITY)`         |
| `product_id`  | String     | `@Column(nullable=false)`                           |
| `quantity`    | int        | `@Column(nullable=false)`                           |
| `unit_price`  | BigDecimal | `@Column(nullable=false, precision=19, scale=2)`    |

Both entities require a `protected` no-arg constructor for JPA.

### 7.2 SpringDataOrderRepository
Interface extending `JpaRepository<OrderJpaEntity, UUID>`. No extra methods at this stage.

### 7.3 OrderJpaAdapter
`@Component`, implements `OrderRepositoryPort`.

| Method      | Transaction         | Behaviour                                                       |
|-------------|---------------------|-----------------------------------------------------------------|
| `save`      | `@Transactional`    | Converts `Order` → `OrderJpaEntity`, saves, converts back      |
| `findById`  | `@Transactional(readOnly=true)` | Loads entity, converts to `Order` via `Order.restore(...)` |

Private helpers: `toEntity(Order)` and `toDomain(OrderJpaEntity)`.

### 7.4 LogOrderEventAdapter
`@Component`, implements `OrderEventPort`.  
Logs: `ORDER_CONFIRMED orderId={} customerId={} total={}`  
In production this class can be replaced by a Kafka or RabbitMQ adapter without touching the application service.

---

## 8. Inbound Adapter — REST

### 8.1 OrderController
`@RestController`, mapped to `/api/orders`.

| HTTP Method | Path                      | Controller method | Success status |
|-------------|---------------------------|-------------------|----------------|
| POST        | `/api/orders`             | `create()`        | 201 Created    |
| POST        | `/api/orders/{id}/confirm`| `confirm()`       | 200 OK         |
| GET         | `/api/orders/{id}`        | `get()`           | 200 OK         |

DTOs (inner records, all fields in English):

| Record                  | Fields                                               | Validation                        |
|-------------------------|------------------------------------------------------|-----------------------------------|
| `ItemRequest`           | `productId`, `quantity`, `unitPrice`                 | `@NotBlank`, `@Positive`, `@NotNull @Positive` |
| `CreateOrderRequest`    | `customerId`, `items`                                | `@NotBlank` on `customerId`       |
| `OrderSummaryResponse`  | `orderId`, `status`, `total`                         | —                                 |
| `ItemDetailResponse`    | `productId`, `quantity`, `unitPrice`, `subtotal`     | —                                 |
| `OrderDetailResponse`   | `orderId`, `customerId`, `status`, `total`, `items`  | —                                 |

### 8.2 RestExceptionHandler
`@RestControllerAdvice`. Maps exceptions to `ProblemDetail`:

| Exception                         | HTTP Status | Title                        |
|-----------------------------------|-------------|------------------------------|
| `DomainRuleException`             | 422         | `"Business rule violation"`  |
| `IllegalArgumentException`        | 400         | `"Invalid parameter"`        |
| `MethodArgumentNotValidException` | 400         | `"Validation failed"`        |

---

## 9. Bean Composition

`OrderConfig` (`@Configuration`) declares beans explicitly so the application service stays framework-free:

| Bean declared           | Resolved by Spring as                               |
|-------------------------|-----------------------------------------------------|
| `OrderApplicationService` | Created by `@Bean` in `OrderConfig`               |
| `CreateOrderUseCase`    | Same `OrderApplicationService` instance             |
| `ConfirmOrderUseCase`   | Same `OrderApplicationService` instance             |
| `GetOrderUseCase`       | Same `OrderApplicationService` instance             |
| `OrderRepositoryPort`   | `OrderJpaAdapter` (`@Component`)                    |
| `OrderEventPort`        | `LogOrderEventAdapter` (`@Component`)               |

---

## 10. Tests

| Type               | Class                        | Covers                                                     |
|--------------------|------------------------------|------------------------------------------------------------|
| Domain unit        | `OrderTest`                  | Invariants: total, confirm, cancel, guard violations       |
| Application unit   | `OrderApplicationServiceTest`| Flows with in-memory repository and event fake             |
| JPA integration    | `OrderJpaAdapterTest`        | Persistence and aggregate reconstruction with H2           |
| Architecture       | `HexagonalArchitectureTest`  | ArchUnit: domain and application free of infra/Spring deps |

---

## 11. Design Decisions

| Decision | Rationale |
|----------|-----------|
| Ports in `application/port/in` and `application/port/out` | Matches the existing project structure |
| `OrderApplicationService` without `@Service` | Keeps the core free of Spring dependency |
| Transactions delimited in JPA adapter | Allows testing the application service without a Spring context |
| All identifiers in English | Consistency with the existing `Money.java`; enforced by NFR-07 |
| `Order.restore()` separate from `Order.create()` | Prevents re-running creation rules when rebuilding from persistence |
| Unit price stored on the item | Preserves the price at the time of purchase if the catalogue changes later |
| `ProblemDetail` titles in English | Consistent with the English-only naming convention |
