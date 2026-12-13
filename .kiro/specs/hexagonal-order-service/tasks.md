# Tasks — Hexagonal Order Service

> **Convention enforced throughout all tasks:** every class name, method name, field name, variable name,
> constant, and string identifier in source code must be in **English**. No Portuguese words in Java source files.

---

## Task 1 — Fix build configuration and application.properties

**Goal:** correct non-standard starter names in `build.gradle.kts`, add the ArchUnit test dependency, and fix
the datasource URL in `application.properties`.

**Files to modify:**
- `build.gradle.kts`
- `src/main/resources/application.properties`

### build.gradle.kts — final state

```kotlin
plugins {
    java
    id("org.springframework.boot") version "4.2.0"
    id("io.spring.dependency-management") version "1.1.7"
}

group = "com.par"
version = "0.0.1-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

repositories {
    mavenCentral()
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

tasks.withType<Test> {
    useJUnitPlatform()
}
```

> The original file had non-existent starters (`spring-boot-h2console`, `spring-boot-starter-data-jpa-test`,
> `spring-boot-starter-webmvc-test`, `spring-boot-starter-validation-test`). Replace the entire `dependencies`
> block with the canonical names above.

### application.properties — final state

```properties
spring.application.name=order-api
server.port=8080
spring.datasource.url=jdbc:h2:mem:dborders;DB_CLOSE_DELAY=-1
spring.datasource.username=sa
spring.datasource.password=
spring.jpa.hibernate.ddl-auto=create-drop
spring.jpa.open-in-view=false
spring.jpa.show-sql=true
spring.h2.console.enabled=true
spring.h2.console.path=/h2-console
logging.level.com.par.order=INFO
```

> Fix: the original URL used `:` as separator before `DB_CLOSE_DELAY` instead of `;`.

**Acceptance criterion:** `./gradlew dependencies` resolves without error; ArchUnit appears in the test classpath.

---

## Task 2 — Domain layer: OrderItem, DomainRuleException, and Order

**Goal:** create the pure domain objects with no framework dependency whatsoever.

**Files to create:**
- `src/main/java/com/par/order/api/domain/model/DomainRuleException.java`
- `src/main/java/com/par/order/api/domain/model/OrderItem.java`
- `src/main/java/com/par/order/api/domain/model/Order.java`

### DomainRuleException.java

```java
package com.par.order.api.domain.model;

public class DomainRuleException extends RuntimeException {
    public DomainRuleException(String message) {
        super(message);
    }
}
```

### OrderItem.java

```java
package com.par.order.api.domain.model;

import java.util.Objects;

public record OrderItem(String productId, int quantity, Money unitPrice) {

    public OrderItem {
        Objects.requireNonNull(productId, "Product is required");
        Objects.requireNonNull(unitPrice, "Unit price is required");
        if (productId.isBlank()) {
            throw new IllegalArgumentException("Product must not be blank");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("Quantity must be positive");
        }
        if (unitPrice.value().signum() <= 0) {
            throw new IllegalArgumentException("Unit price must be greater than zero");
        }
    }

    public Money subtotal() {
        return unitPrice.multiply(quantity);
    }
}
```

### Order.java

```java
package com.par.order.api.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public class Order {

    public enum Status {
        DRAFT, CONFIRMED, CANCELLED
    }

    private final UUID id;
    private final String customerId;
    private final List<OrderItem> items;
    private Status status;

    private Order(UUID id, String customerId, List<OrderItem> items, Status status) {
        this.id = Objects.requireNonNull(id);
        this.customerId = Objects.requireNonNull(customerId);
        this.items = new ArrayList<>(Objects.requireNonNull(items));
        this.status = Objects.requireNonNull(status);
    }

    public static Order create(String customerId) {
        if (customerId == null || customerId.isBlank()) {
            throw new IllegalArgumentException("Customer is required");
        }
        return new Order(UUID.randomUUID(), customerId.trim(), List.of(), Status.DRAFT);
    }

    public static Order restore(UUID id, String customerId, List<OrderItem> items, Status status) {
        if (customerId == null || customerId.isBlank()) {
            throw new IllegalArgumentException("Customer is required");
        }
        return new Order(id, customerId, items, status);
    }

    public void addItem(String productId, int quantity, Money unitPrice) {
        validateEditable();
        items.add(new OrderItem(productId, quantity, unitPrice));
    }

    public void removeItem(String productId) {
        validateEditable();
        boolean removed = items.removeIf(item -> item.productId().equals(productId));
        if (!removed) {
            throw new DomainRuleException("Product not found in order: " + productId);
        }
    }

    public void confirm() {
        validateEditable();
        if (items.isEmpty()) {
            throw new DomainRuleException("Cannot confirm an order with no items");
        }
        status = Status.CONFIRMED;
    }

    public void cancel() {
        validateEditable();
        status = Status.CANCELLED;
    }

    private void validateEditable() {
        if (status != Status.DRAFT) {
            throw new DomainRuleException("Only DRAFT orders can be modified");
        }
    }

    public Money calculateTotal() {
        return items.stream()
                .map(OrderItem::subtotal)
                .reduce(Money.zero(), Money::sum);
    }

    public UUID getId()               { return id; }
    public String getCustomerId()     { return customerId; }
    public List<OrderItem> getItems() { return List.copyOf(items); }
    public Status getStatus()         { return status; }
}
```

**Acceptance criterion:** all three files compile with zero imports from `org.springframework`, `jakarta`, or any HTTP library.

---

## Task 3 — Input Ports

**Goal:** define the contracts that describe what the core offers to the outside world.

**Files to create:**
- `src/main/java/com/par/order/api/application/port/in/CreateOrderUseCase.java`
- `src/main/java/com/par/order/api/application/port/in/ConfirmOrderUseCase.java`
- `src/main/java/com/par/order/api/application/port/in/GetOrderUseCase.java`

### CreateOrderUseCase.java

```java
package com.par.order.api.application.port.in;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface CreateOrderUseCase {

    record ItemCommand(String productId, int quantity, BigDecimal unitPrice) {}

    record Command(String customerId, List<ItemCommand> items) {}

    record Result(UUID orderId, String status, BigDecimal total) {}

    Result execute(Command command);
}
```

### ConfirmOrderUseCase.java

```java
package com.par.order.api.application.port.in;

import java.math.BigDecimal;
import java.util.UUID;

public interface ConfirmOrderUseCase {

    record Result(UUID orderId, String status, BigDecimal total) {}

    Result execute(UUID orderId);
}
```

### GetOrderUseCase.java

```java
package com.par.order.api.application.port.in;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface GetOrderUseCase {

    record ItemResult(String productId, int quantity, BigDecimal unitPrice, BigDecimal subtotal) {}

    record Result(UUID orderId, String customerId, String status,
                  BigDecimal total, List<ItemResult> items) {}

    Result execute(UUID orderId);
}
```

**Acceptance criterion:** interfaces compile using only JDK types. No framework imports.

---

## Task 4 — Output Ports

**Goal:** define the contracts for external capabilities required by the core.

**Files to create:**
- `src/main/java/com/par/order/api/application/port/out/OrderRepositoryPort.java`
- `src/main/java/com/par/order/api/application/port/out/OrderEventPort.java`

### OrderRepositoryPort.java

```java
package com.par.order.api.application.port.out;

import com.par.order.api.domain.model.Order;

import java.util.Optional;
import java.util.UUID;

public interface OrderRepositoryPort {
    Order save(Order order);
    Optional<Order> findById(UUID id);
}
```

### OrderEventPort.java

```java
package com.par.order.api.application.port.out;

import com.par.order.api.domain.model.Order;

public interface OrderEventPort {
    void publishOrderConfirmed(Order order);
}
```

**Acceptance criterion:** interfaces reference only domain types and JDK types.

---

## Task 5 — Application Service (OrderApplicationService)

**Goal:** orchestrate use cases by coordinating the domain and output ports, with no Spring or JPA dependency.

**File to create:**
- `src/main/java/com/par/order/api/application/OrderApplicationService.java`

Requirements:
- Implements `CreateOrderUseCase`, `ConfirmOrderUseCase`, and `GetOrderUseCase`.
- Receives `OrderRepositoryPort` and `OrderEventPort` via constructor.
- No Spring annotations (`@Service`, `@Component`, `@Transactional`).
- Throws `DomainRuleException("Order not found: {id}")` when the order does not exist.

```java
package com.par.order.api.application;

import com.par.order.api.application.port.in.ConfirmOrderUseCase;
import com.par.order.api.application.port.in.CreateOrderUseCase;
import com.par.order.api.application.port.in.GetOrderUseCase;
import com.par.order.api.application.port.out.OrderEventPort;
import com.par.order.api.application.port.out.OrderRepositoryPort;
import com.par.order.api.domain.model.DomainRuleException;
import com.par.order.api.domain.model.Money;
import com.par.order.api.domain.model.Order;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

public class OrderApplicationService
        implements CreateOrderUseCase, ConfirmOrderUseCase, GetOrderUseCase {

    private final OrderRepositoryPort repositoryPort;
    private final OrderEventPort eventPort;

    public OrderApplicationService(OrderRepositoryPort repositoryPort, OrderEventPort eventPort) {
        this.repositoryPort = Objects.requireNonNull(repositoryPort, "Repository port is required");
        this.eventPort = Objects.requireNonNull(eventPort, "Event port is required");
    }

    @Override
    public CreateOrderUseCase.Result execute(CreateOrderUseCase.Command command) {
        Objects.requireNonNull(command, "Command is required");
        Order order = Order.create(command.customerId());
        if (command.items() != null) {
            for (CreateOrderUseCase.ItemCommand item : command.items()) {
                Objects.requireNonNull(item, "Item must not be null");
                order.addItem(item.productId(), item.quantity(), new Money(item.unitPrice()));
            }
        }
        Order saved = repositoryPort.save(order);
        return new CreateOrderUseCase.Result(
                saved.getId(), saved.getStatus().name(), saved.calculateTotal().value());
    }

    @Override
    public ConfirmOrderUseCase.Result execute(UUID orderId) {
        Objects.requireNonNull(orderId, "Order ID is required");
        Order order = repositoryPort.findById(orderId)
                .orElseThrow(() -> new DomainRuleException("Order not found: " + orderId));
        order.confirm();
        Order saved = repositoryPort.save(order);
        eventPort.publishOrderConfirmed(saved);
        return new ConfirmOrderUseCase.Result(
                saved.getId(), saved.getStatus().name(), saved.calculateTotal().value());
    }

    @Override
    public GetOrderUseCase.Result execute(UUID orderId) {
        Objects.requireNonNull(orderId, "Order ID is required");
        Order order = repositoryPort.findById(orderId)
                .orElseThrow(() -> new DomainRuleException("Order not found: " + orderId));
        List<GetOrderUseCase.ItemResult> items = order.getItems().stream()
                .map(item -> new GetOrderUseCase.ItemResult(
                        item.productId(),
                        item.quantity(),
                        item.unitPrice().value(),
                        item.subtotal().value()))
                .toList();
        return new GetOrderUseCase.Result(
                order.getId(), order.getCustomerId(), order.getStatus().name(),
                order.calculateTotal().value(), items);
    }
}
```

**Acceptance criterion:** class compiles without importing anything from `org.springframework` or `jakarta`.

---

## Task 6 — Outbound Adapters: JPA persistence and event log

**Goal:** implement `OrderRepositoryPort` with Spring Data JPA and `OrderEventPort` with a log adapter.

**Files to create:**
- `src/main/java/com/par/order/api/infrastructure/adapter/out/persistence/OrderItemJpaEntity.java`
- `src/main/java/com/par/order/api/infrastructure/adapter/out/persistence/OrderJpaEntity.java`
- `src/main/java/com/par/order/api/infrastructure/adapter/out/persistence/SpringDataOrderRepository.java`
- `src/main/java/com/par/order/api/infrastructure/adapter/out/persistence/OrderJpaAdapter.java`
- `src/main/java/com/par/order/api/infrastructure/adapter/out/event/LogOrderEventAdapter.java`

### OrderItemJpaEntity.java

```java
package com.par.order.api.infrastructure.adapter.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;

@Entity
@Table(name = "order_items")
public class OrderItemJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "product_id", nullable = false)
    private String productId;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "unit_price", nullable = false, precision = 19, scale = 2)
    private BigDecimal unitPrice;

    protected OrderItemJpaEntity() {}

    public OrderItemJpaEntity(String productId, int quantity, BigDecimal unitPrice) {
        this.productId = productId;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
    }

    public String getProductId()     { return productId; }
    public int getQuantity()         { return quantity; }
    public BigDecimal getUnitPrice() { return unitPrice; }
}
```

### OrderJpaEntity.java

```java
package com.par.order.api.infrastructure.adapter.out.persistence;

import com.par.order.api.domain.model.Order;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "orders")
public class OrderJpaEntity {

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "customer_id", nullable = false)
    private String customerId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Order.Status status;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "order_id", nullable = false)
    private List<OrderItemJpaEntity> items = new ArrayList<>();

    protected OrderJpaEntity() {}

    public OrderJpaEntity(UUID id, String customerId, Order.Status status,
                          List<OrderItemJpaEntity> items) {
        this.id = id;
        this.customerId = customerId;
        this.status = status;
        this.items = new ArrayList<>(items);
    }

    public UUID getId()                          { return id; }
    public String getCustomerId()                { return customerId; }
    public Order.Status getStatus()              { return status; }
    public List<OrderItemJpaEntity> getItems()   { return items; }
}
```

### SpringDataOrderRepository.java

```java
package com.par.order.api.infrastructure.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface SpringDataOrderRepository extends JpaRepository<OrderJpaEntity, UUID> {}
```

### OrderJpaAdapter.java

```java
package com.par.order.api.infrastructure.adapter.out.persistence;

import com.par.order.api.application.port.out.OrderRepositoryPort;
import com.par.order.api.domain.model.Money;
import com.par.order.api.domain.model.Order;
import com.par.order.api.domain.model.OrderItem;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
public class OrderJpaAdapter implements OrderRepositoryPort {

    private final SpringDataOrderRepository jpaRepository;

    public OrderJpaAdapter(SpringDataOrderRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    @Transactional
    public Order save(Order order) {
        return toDomain(jpaRepository.save(toEntity(order)));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Order> findById(UUID id) {
        return jpaRepository.findById(id).map(this::toDomain);
    }

    private OrderJpaEntity toEntity(Order order) {
        List<OrderItemJpaEntity> items = order.getItems().stream()
                .map(item -> new OrderItemJpaEntity(
                        item.productId(), item.quantity(), item.unitPrice().value()))
                .toList();
        return new OrderJpaEntity(order.getId(), order.getCustomerId(), order.getStatus(), items);
    }

    private Order toDomain(OrderJpaEntity entity) {
        List<OrderItem> items = entity.getItems().stream()
                .map(item -> new OrderItem(
                        item.getProductId(), item.getQuantity(), new Money(item.getUnitPrice())))
                .toList();
        return Order.restore(entity.getId(), entity.getCustomerId(), items, entity.getStatus());
    }
}
```

### LogOrderEventAdapter.java

```java
package com.par.order.api.infrastructure.adapter.out.event;

import com.par.order.api.application.port.out.OrderEventPort;
import com.par.order.api.domain.model.Order;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class LogOrderEventAdapter implements OrderEventPort {

    private static final Logger log = LoggerFactory.getLogger(LogOrderEventAdapter.class);

    @Override
    public void publishOrderConfirmed(Order order) {
        log.info("ORDER_CONFIRMED orderId={} customerId={} total={}",
                order.getId(), order.getCustomerId(), order.calculateTotal().value());
    }
}
```

**Acceptance criterion:** application starts without error; `POST /api/orders` persists and returns 201.

---

## Task 7 — Inbound Adapter: REST Controller and Exception Handler

**Goal:** expose the use cases over HTTP.

**Files to create:**
- `src/main/java/com/par/order/api/infrastructure/adapter/in/web/OrderController.java`
- `src/main/java/com/par/order/api/infrastructure/adapter/in/web/RestExceptionHandler.java`

### OrderController.java

```java
package com.par.order.api.infrastructure.adapter.in.web;

import com.par.order.api.application.port.in.ConfirmOrderUseCase;
import com.par.order.api.application.port.in.CreateOrderUseCase;
import com.par.order.api.application.port.in.GetOrderUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final CreateOrderUseCase createUseCase;
    private final ConfirmOrderUseCase confirmUseCase;
    private final GetOrderUseCase getUseCase;

    public OrderController(CreateOrderUseCase createUseCase,
                           ConfirmOrderUseCase confirmUseCase,
                           GetOrderUseCase getUseCase) {
        this.createUseCase = createUseCase;
        this.confirmUseCase = confirmUseCase;
        this.getUseCase = getUseCase;
    }

    // ── DTOs ──────────────────────────────────────────────────────────────

    public record ItemRequest(
            @NotBlank String productId,
            @Positive int quantity,
            @NotNull @Positive BigDecimal unitPrice) {}

    public record CreateOrderRequest(
            @NotBlank String customerId,
            List<@Valid ItemRequest> items) {}

    public record OrderSummaryResponse(UUID orderId, String status, BigDecimal total) {}

    public record ItemDetailResponse(
            String productId, int quantity, BigDecimal unitPrice, BigDecimal subtotal) {}

    public record OrderDetailResponse(
            UUID orderId, String customerId, String status,
            BigDecimal total, List<ItemDetailResponse> items) {}

    // ── Endpoints ─────────────────────────────────────────────────────────

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrderSummaryResponse create(@Valid @RequestBody CreateOrderRequest request) {
        List<CreateOrderUseCase.ItemCommand> items = request.items() == null
                ? List.of()
                : request.items().stream()
                        .map(i -> new CreateOrderUseCase.ItemCommand(
                                i.productId(), i.quantity(), i.unitPrice()))
                        .toList();
        var result = createUseCase.execute(
                new CreateOrderUseCase.Command(request.customerId(), items));
        return new OrderSummaryResponse(result.orderId(), result.status(), result.total());
    }

    @PostMapping("/{orderId}/confirm")
    public OrderSummaryResponse confirm(@PathVariable UUID orderId) {
        var result = confirmUseCase.execute(orderId);
        return new OrderSummaryResponse(result.orderId(), result.status(), result.total());
    }

    @GetMapping("/{orderId}")
    public OrderDetailResponse get(@PathVariable UUID orderId) {
        var result = getUseCase.execute(orderId);
        List<ItemDetailResponse> items = result.items().stream()
                .map(i -> new ItemDetailResponse(
                        i.productId(), i.quantity(), i.unitPrice(), i.subtotal()))
                .toList();
        return new OrderDetailResponse(
                result.orderId(), result.customerId(), result.status(), result.total(), items);
    }
}
```

### RestExceptionHandler.java

```java
package com.par.order.api.infrastructure.adapter.in.web;

import com.par.order.api.domain.model.DomainRuleException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class RestExceptionHandler {

    @ExceptionHandler(DomainRuleException.class)
    public ProblemDetail handleDomainRule(DomainRuleException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage());
        problem.setTitle("Business rule violation");
        return problem;
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleIllegalArgument(IllegalArgumentException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle("Invalid parameter");
        return problem;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, "One or more fields are invalid");
        problem.setTitle("Validation failed");
        return problem;
    }
}
```

**Acceptance criterion:** the three endpoints return the correct HTTP statuses and JSON bodies.

---

## Task 8 — Bean Composition (OrderConfig)

**Goal:** wire the application service to the port implementations, keeping the service framework-free.

**File to create:**
- `src/main/java/com/par/order/api/infrastructure/adapter/config/OrderConfig.java`

```java
package com.par.order.api.infrastructure.adapter.config;

import com.par.order.api.application.OrderApplicationService;
import com.par.order.api.application.port.in.ConfirmOrderUseCase;
import com.par.order.api.application.port.in.CreateOrderUseCase;
import com.par.order.api.application.port.in.GetOrderUseCase;
import com.par.order.api.application.port.out.OrderEventPort;
import com.par.order.api.application.port.out.OrderRepositoryPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OrderConfig {

    @Bean
    public OrderApplicationService orderApplicationService(
            OrderRepositoryPort repositoryPort,
            OrderEventPort eventPort) {
        return new OrderApplicationService(repositoryPort, eventPort);
    }

    @Bean
    public CreateOrderUseCase createOrderUseCase(OrderApplicationService service) {
        return service;
    }

    @Bean
    public ConfirmOrderUseCase confirmOrderUseCase(OrderApplicationService service) {
        return service;
    }

    @Bean
    public GetOrderUseCase getOrderUseCase(OrderApplicationService service) {
        return service;
    }
}
```

**Acceptance criterion:** application starts with all beans resolved; no `NoSuchBeanDefinitionException`.

---

## Task 9 — Automated Tests

**Goal:** cover domain invariants, application flows, JPA persistence, and architectural dependency rules.

**Files to create:**
- `src/test/java/com/par/order/api/domain/model/OrderTest.java`
- `src/test/java/com/par/order/api/application/OrderApplicationServiceTest.java`
- `src/test/java/com/par/order/api/infrastructure/adapter/out/persistence/OrderJpaAdapterTest.java`
- `src/test/java/com/par/order/api/HexagonalArchitectureTest.java`

### OrderTest.java

Cover the following scenarios (use English method names for all test methods):

| Test method                                   | Scenario                                              |
|-----------------------------------------------|-------------------------------------------------------|
| `createOrder_withItems_calculatesTotal`        | Two items added → `DRAFT`, correct total              |
| `confirmOrder_withNoItems_throwsDomainRule`    | `confirm()` on empty order → `DomainRuleException`    |
| `confirmOrder_withItems_setsConfirmedStatus`   | `confirm()` on order with items → `CONFIRMED`         |
| `addItemToConfirmedOrder_throwsDomainRule`     | `addItem()` after confirmation → `DomainRuleException`|
| `cancelOrder_draft_setsCancelledStatus`        | `cancel()` on `DRAFT` → `CANCELLED`                   |

```java
package com.par.order.api.domain.model;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OrderTest {

    @Test
    void createOrder_withItems_calculatesTotal() {
        Order order = Order.create("customer-1");
        order.addItem("product-a", 2, new Money(new BigDecimal("30.00")));
        order.addItem("product-b", 1, new Money(new BigDecimal("15.50")));

        assertEquals(Order.Status.DRAFT, order.getStatus());
        assertEquals(new BigDecimal("75.50"), order.calculateTotal().value());
    }

    @Test
    void confirmOrder_withNoItems_throwsDomainRule() {
        Order order = Order.create("customer-1");
        assertThrows(DomainRuleException.class, order::confirm);
    }

    @Test
    void confirmOrder_withItems_setsConfirmedStatus() {
        Order order = Order.create("customer-1");
        order.addItem("product-a", 1, new Money(new BigDecimal("20.00")));
        order.confirm();
        assertEquals(Order.Status.CONFIRMED, order.getStatus());
    }

    @Test
    void addItemToConfirmedOrder_throwsDomainRule() {
        Order order = Order.create("customer-1");
        order.addItem("product-a", 1, new Money(new BigDecimal("20.00")));
        order.confirm();
        assertThrows(DomainRuleException.class,
                () -> order.addItem("product-b", 1, new Money(new BigDecimal("10.00"))));
    }

    @Test
    void cancelOrder_draft_setsCancelledStatus() {
        Order order = Order.create("customer-1");
        order.cancel();
        assertEquals(Order.Status.CANCELLED, order.getStatus());
    }
}
```

### OrderApplicationServiceTest.java

Use an in-memory repository (`Map<UUID, Order>`) and an event fake (`List<Order>`).

```java
package com.par.order.api.application;

import com.par.order.api.application.port.in.ConfirmOrderUseCase;
import com.par.order.api.application.port.in.CreateOrderUseCase;
import com.par.order.api.application.port.in.GetOrderUseCase;
import com.par.order.api.application.port.out.OrderEventPort;
import com.par.order.api.application.port.out.OrderRepositoryPort;
import com.par.order.api.domain.model.DomainRuleException;
import com.par.order.api.domain.model.Order;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OrderApplicationServiceTest {

    static class InMemoryOrderRepository implements OrderRepositoryPort {
        private final Map<UUID, Order> store = new HashMap<>();

        @Override
        public Order save(Order order) {
            store.put(order.getId(), order);
            return order;
        }

        @Override
        public Optional<Order> findById(UUID id) {
            return Optional.ofNullable(store.get(id));
        }
    }

    @Test
    void createAndConfirmOrder_publishesEvent() {
        var repository = new InMemoryOrderRepository();
        List<Order> publishedEvents = new ArrayList<>();
        OrderEventPort eventPort = publishedEvents::add;
        var service = new OrderApplicationService(repository, eventPort);

        CreateOrderUseCase.Result created = service.execute(
                new CreateOrderUseCase.Command(
                        "customer-123",
                        List.of(new CreateOrderUseCase.ItemCommand(
                                "product-1", 2, new BigDecimal("45.50")))));

        ConfirmOrderUseCase.Result confirmed = service.execute(created.orderId());

        assertEquals("DRAFT", created.status());
        assertEquals("CONFIRMED", confirmed.status());
        assertEquals(new BigDecimal("91.00"), confirmed.total());
        assertEquals(1, publishedEvents.size());
    }

    @Test
    void confirmNonExistentOrder_throwsDomainRule() {
        var service = new OrderApplicationService(
                new InMemoryOrderRepository(), order -> {});
        assertThrows(DomainRuleException.class,
                () -> service.execute(UUID.randomUUID()));
    }

    @Test
    void getOrder_returnsCorrectItemSubtotals() {
        var repository = new InMemoryOrderRepository();
        var service = new OrderApplicationService(repository, order -> {});

        CreateOrderUseCase.Result created = service.execute(
                new CreateOrderUseCase.Command(
                        "customer-456",
                        List.of(new CreateOrderUseCase.ItemCommand(
                                "product-x", 3, new BigDecimal("10.00")))));

        GetOrderUseCase.Result result = service.execute(created.orderId());

        assertEquals(1, result.items().size());
        assertEquals(new BigDecimal("30.00"), result.items().get(0).subtotal());
    }
}
```

### OrderJpaAdapterTest.java

```java
package com.par.order.api.infrastructure.adapter.out.persistence;

import com.par.order.api.domain.model.Money;
import com.par.order.api.domain.model.Order;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DataJpaTest
@Import(OrderJpaAdapter.class)
class OrderJpaAdapterTest {

    @Autowired
    private OrderJpaAdapter adapter;

    @Test
    void saveAndRetrieveOrder_preservesStateAndItems() {
        Order order = Order.create("customer-777");
        order.addItem("product-10", 3, new Money(new BigDecimal("25.00")));
        order.confirm();

        adapter.save(order);

        Order retrieved = adapter.findById(order.getId()).orElseThrow();
        assertEquals(Order.Status.CONFIRMED, retrieved.getStatus());
        assertEquals(new BigDecimal("75.00"), retrieved.calculateTotal().value());
        assertEquals(1, retrieved.getItems().size());
    }
}
```

### HexagonalArchitectureTest.java

```java
package com.par.order.api;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

@AnalyzeClasses(
        packages = "com.par.order.api",
        importOptions = ImportOption.DoNotIncludeTests.class)
class HexagonalArchitectureTest {

    @ArchTest
    static final ArchRule domain_does_not_depend_on_frameworks =
            noClasses()
                    .that().resideInAPackage("..domain..")
                    .should().dependOnClassesThat().resideInAnyPackage(
                            "..application..",
                            "..infrastructure..",
                            "org.springframework..",
                            "jakarta.persistence..");

    @ArchTest
    static final ArchRule application_does_not_depend_on_adapters =
            noClasses()
                    .that().resideInAPackage("..application..")
                    .should().dependOnClassesThat().resideInAnyPackage(
                            "..infrastructure..",
                            "org.springframework..",
                            "jakarta.persistence..");
}
```

**Acceptance criterion:** `./gradlew test` is green with all tests passing.

---

## Task 10 — End-to-End Verification

**Goal:** confirm the full order lifecycle works correctly.

**Steps:**
1. Run `./gradlew build` and confirm `BUILD SUCCESSFUL`.
2. Start the application manually: `./gradlew bootRun`.
3. Run the cURL commands below and verify the expected HTTP status and response body for each.

### Create order — 201 Created

```bash
curl -i -X POST http://localhost:8080/api/orders \
  -H "Content-Type: application/json" \
  -d '{
    "customerId": "customer-001",
    "items": [
      { "productId": "notebook-pro", "quantity": 1, "unitPrice": 4500.00 },
      { "productId": "mouse-wireless", "quantity": 2, "unitPrice": 120.00 }
    ]
  }'
```

Expected: `201 Created`, body with `"status": "DRAFT"` and `"total": 4740.00`.  
Copy the `orderId` for the next calls.

### Confirm order — 200 OK

```bash
curl -i -X POST http://localhost:8080/api/orders/{orderId}/confirm
```

Expected: `200 OK`, body with `"status": "CONFIRMED"`.  
Check application log for `ORDER_CONFIRMED orderId=...`.

### Get order — 200 OK

```bash
curl -i http://localhost:8080/api/orders/{orderId}
```

Expected: `200 OK` with full details including item subtotals.

### Business rule violation — 422 Unprocessable Entity

```bash
# 1. Create an order with no items
curl -i -X POST http://localhost:8080/api/orders \
  -H "Content-Type: application/json" \
  -d '{"customerId": "customer-empty", "items": []}'

# 2. Try to confirm it (copy the orderId from the response above)
curl -i -X POST http://localhost:8080/api/orders/{orderId}/confirm
```

Expected: `422 Unprocessable Entity` with `ProblemDetail`:

```json
{
  "type": "about:blank",
  "title": "Business rule violation",
  "status": 422,
  "detail": "Cannot confirm an order with no items"
}
```

**Acceptance criterion:** all scenarios above produce the expected HTTP statuses and response bodies.
