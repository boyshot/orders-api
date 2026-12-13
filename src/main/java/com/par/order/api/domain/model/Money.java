package com.par.order.api.domain.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

public record Money(BigDecimal value) {
  public Money {
    Objects.requireNonNull(value, "Monetary value is required");
    if (value.signum() < 0) {
      throw new IllegalArgumentException("Value cannot be negative");
    }
    value = value.setScale(2, RoundingMode.HALF_UP);
  }

  public static Money zero() {
    return new Money(BigDecimal.ZERO);
  }

  public Money sum(Money other) {
    Objects.requireNonNull(other, "Other value is required");
    return new Money(value.add(other.value));
  }

  public Money multiply(int quantity) {
    if (quantity <= 0) {
      throw new IllegalArgumentException("Quantity must be positive");
    }
    return new Money(value.multiply(BigDecimal.valueOf(quantity)));
  }
}
