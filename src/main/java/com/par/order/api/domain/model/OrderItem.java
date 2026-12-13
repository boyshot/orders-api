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
