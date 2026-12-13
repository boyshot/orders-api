package com.par.order.api.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.par.order.api.application.port.in.ConfirmOrderUseCase;
import com.par.order.api.application.port.in.CreateOrderUseCase;
import com.par.order.api.application.port.in.GetOrderUseCase;
import com.par.order.api.application.port.out.OrderEventPort;
import com.par.order.api.application.port.out.OrderRepositoryPort;
import com.par.order.api.domain.model.DomainRuleException;
import com.par.order.api.domain.model.Order;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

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

    CreateOrderUseCase.Result created =
        service.execute(
            new CreateOrderUseCase.Command(
                "customer-123",
                List.of(
                    new CreateOrderUseCase.ItemCommand("product-1", 2, new BigDecimal("45.50")))));

    ConfirmOrderUseCase.Result confirmed = service.execute(created.orderId());

    assertEquals("DRAFT", created.status());
    assertEquals("CONFIRMED", confirmed.status());
    assertEquals(new BigDecimal("91.00"), confirmed.total());
    assertEquals(1, publishedEvents.size());
  }

  @Test
  void createOrder_withoutItems_createsEmptyDraftOrder() {
    var repository = new InMemoryOrderRepository();
    var service = new OrderApplicationService(repository, order -> {});

    CreateOrderUseCase.Result created =
        service.execute(new CreateOrderUseCase.Command("customer-123", null));

    assertEquals("DRAFT", created.status());
    assertEquals(new BigDecimal("0.00"), created.total());
    assertEquals(0, repository.findById(created.orderId()).orElseThrow().getItems().size());
  }

  @Test
  void confirmNonExistentOrder_throwsDomainRule() {
    var service = new OrderApplicationService(new InMemoryOrderRepository(), order -> {});
    assertThrows(DomainRuleException.class, () -> service.execute(UUID.randomUUID()));
  }

  @Test
  void getNonExistentOrder_throwsDomainRule() {
    var service = new OrderApplicationService(new InMemoryOrderRepository(), order -> {});

    assertThrows(DomainRuleException.class, () -> service.get(UUID.randomUUID()));
  }

  @Test
  void getOrder_returnsCorrectItemSubtotals() {
    var repository = new InMemoryOrderRepository();
    var service = new OrderApplicationService(repository, order -> {});

    CreateOrderUseCase.Result created =
        service.execute(
            new CreateOrderUseCase.Command(
                "customer-456",
                List.of(
                    new CreateOrderUseCase.ItemCommand("product-x", 3, new BigDecimal("10.00")))));

    GetOrderUseCase.Result result = service.get(created.orderId());

    assertEquals(1, result.items().size());
    assertEquals(new BigDecimal("30.00"), result.items().get(0).subtotal());
  }
}
