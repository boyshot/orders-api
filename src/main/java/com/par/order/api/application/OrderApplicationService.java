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

/**
 * Orchestrates the three order use cases. Implements CreateOrderUseCase and ConfirmOrderUseCase
 * directly. GetOrderUseCase cannot be implemented on the same class because Java does not allow two
 * methods with the same parameter types but different return types — both ConfirmOrderUseCase and
 * GetOrderUseCase declare execute(UUID orderId) with incompatible return types. The get() method
 * satisfies GetOrderUseCase and is wired via a method-reference bean in OrderConfig.
 */
public class OrderApplicationService implements CreateOrderUseCase, ConfirmOrderUseCase {

  private final OrderRepositoryPort repositoryPort;
  private final OrderEventPort eventPort;

  public OrderApplicationService(OrderRepositoryPort repositoryPort, OrderEventPort eventPort) {
    this.repositoryPort = Objects.requireNonNull(repositoryPort, "Repository port is required");
    this.eventPort = Objects.requireNonNull(eventPort, "Event port is required");
  }

  // CreateOrderUseCase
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

  // ConfirmOrderUseCase
  @Override
  public ConfirmOrderUseCase.Result execute(UUID orderId) {
    Objects.requireNonNull(orderId, "Order ID is required");
    Order order =
        repositoryPort
            .findById(orderId)
            .orElseThrow(() -> new DomainRuleException("Order not found: " + orderId));
    order.confirm();
    Order saved = repositoryPort.save(order);
    eventPort.publishOrderConfirmed(saved);
    return new ConfirmOrderUseCase.Result(
        saved.getId(), saved.getStatus().name(), saved.calculateTotal().value());
  }

  // GetOrderUseCase — named get() to avoid clash with execute(UUID) above;
  // wired as a GetOrderUseCase bean via service::get in OrderConfig.
  public GetOrderUseCase.Result get(UUID orderId) {
    Objects.requireNonNull(orderId, "Order ID is required");
    Order order =
        repositoryPort
            .findById(orderId)
            .orElseThrow(() -> new DomainRuleException("Order not found: " + orderId));
    List<GetOrderUseCase.ItemResult> items =
        order.getItems().stream()
            .map(
                item ->
                    new GetOrderUseCase.ItemResult(
                        item.productId(),
                        item.quantity(),
                        item.unitPrice().value(),
                        item.subtotal().value()))
            .toList();
    return new GetOrderUseCase.Result(
        order.getId(),
        order.getCustomerId(),
        order.getStatus().name(),
        order.calculateTotal().value(),
        items);
  }
}
