package com.par.order.api.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class OrderItemTest {

  @Test
  void createOrderItem_withValidValuesCalculatesSubtotal() {
    OrderItem item = new OrderItem("product-a", 3, new Money(new BigDecimal("2.50")));

    assertEquals(new BigDecimal("7.50"), item.subtotal().value());
  }

  @Test
  void createOrderItem_withNullProductOrPrice_throwsNullPointer() {
    Money price = new Money(new BigDecimal("2.50"));

    assertThrows(NullPointerException.class, () -> new OrderItem(null, 1, price));
    assertThrows(NullPointerException.class, () -> new OrderItem("product-a", 1, null));
  }

  @Test
  void createOrderItem_withBlankProduct_throwsIllegalArgument() {
    assertThrows(
        IllegalArgumentException.class,
        () -> new OrderItem("  ", 1, new Money(new BigDecimal("2.50"))));
  }

  @Test
  void createOrderItem_withNonPositiveQuantity_throwsIllegalArgument() {
    Money price = new Money(new BigDecimal("2.50"));

    assertThrows(IllegalArgumentException.class, () -> new OrderItem("product-a", 0, price));
    assertThrows(IllegalArgumentException.class, () -> new OrderItem("product-a", -1, price));
  }

  @Test
  void createOrderItem_withZeroPrice_throwsIllegalArgument() {
    assertThrows(
        IllegalArgumentException.class,
        () -> new OrderItem("product-a", 1, new Money(BigDecimal.ZERO)));
  }
}
