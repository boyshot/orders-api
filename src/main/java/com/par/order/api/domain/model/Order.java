package com.par.order.api.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public class Order {

  public enum Status {
    DRAFT,
    CONFIRMED,
    CANCELLED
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
    return items.stream().map(OrderItem::subtotal).reduce(Money.zero(), Money::sum);
  }

  public UUID getId() {
    return id;
  }

  public String getCustomerId() {
    return customerId;
  }

  public List<OrderItem> getItems() {
    return List.copyOf(items);
  }

  public Status getStatus() {
    return status;
  }
}
