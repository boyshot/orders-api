package com.par.order.api.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OrderTest {

  @Test
  void createOrder_trimsCustomerIdAndStartsWithNoItems() {
    Order order = Order.create(" customer-1 ");

    assertEquals("customer-1", order.getCustomerId());
    assertEquals(Order.Status.DRAFT, order.getStatus());
    assertTrue(order.getItems().isEmpty());
    assertEquals(BigDecimal.ZERO.setScale(2), order.calculateTotal().value());
  }

  @Test
  void createOrder_withNullOrBlankCustomer_throwsIllegalArgument() {
    assertThrows(IllegalArgumentException.class, () -> Order.create(null));
    assertThrows(IllegalArgumentException.class, () -> Order.create("  "));
  }

  @Test
  void restoreOrder_preservesStateAndCopiesItems() {
    UUID id = UUID.randomUUID();
    List<OrderItem> items =
        new ArrayList<>(List.of(new OrderItem("product-a", 1, new Money(new BigDecimal("10")))));

    Order order = Order.restore(id, " customer-1 ", items, Order.Status.CONFIRMED);
    items.clear();

    assertEquals(id, order.getId());
    assertEquals(" customer-1 ", order.getCustomerId());
    assertEquals(Order.Status.CONFIRMED, order.getStatus());
    assertEquals(1, order.getItems().size());
    assertNotSame(items, order.getItems());
    assertThrows(UnsupportedOperationException.class, () -> order.getItems().clear());
  }

  @Test
  void restoreOrder_withNullOrBlankCustomer_throwsIllegalArgument() {
    assertThrows(
        IllegalArgumentException.class,
        () -> Order.restore(UUID.randomUUID(), null, List.of(), Order.Status.DRAFT));
    assertThrows(
        IllegalArgumentException.class,
        () -> Order.restore(UUID.randomUUID(), "  ", List.of(), Order.Status.DRAFT));
  }

  @Test
  void restoreOrder_withNullRequiredState_throwsNullPointer() {
    assertThrows(
        NullPointerException.class,
        () -> Order.restore(null, "customer-1", List.of(), Order.Status.DRAFT));
    assertThrows(
        NullPointerException.class,
        () -> Order.restore(UUID.randomUUID(), "customer-1", null, Order.Status.DRAFT));
    assertThrows(
        NullPointerException.class,
        () -> Order.restore(UUID.randomUUID(), "customer-1", List.of(), null));
  }

  @Test
  void createOrder_withItems_calculatesTotal() {
    Order order = Order.create("customer-1");
    order.addItem("product-a", 2, new Money(new BigDecimal("30.00")));
    order.addItem("product-b", 1, new Money(new BigDecimal("15.50")));
    assertEquals(Order.Status.DRAFT, order.getStatus());
    assertEquals(new BigDecimal("75.50"), order.calculateTotal().value());
  }

  @Test
  void removeItem_existingProduct_removesItFromOrder() {
    Order order = Order.create("customer-1");
    order.addItem("product-a", 1, new Money(new BigDecimal("20.00")));
    order.addItem("product-b", 2, new Money(new BigDecimal("10.00")));

    order.removeItem("product-a");

    assertEquals(1, order.getItems().size());
    assertEquals("product-b", order.getItems().get(0).productId());
  }

  @Test
  void removeItem_missingProduct_throwsDomainRule() {
    Order order = Order.create("customer-1");

    assertThrows(DomainRuleException.class, () -> order.removeItem("product-a"));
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
    assertThrows(
        DomainRuleException.class,
        () -> order.addItem("product-b", 1, new Money(new BigDecimal("10.00"))));
  }

  @Test
  void cancelOrder_draft_setsCancelledStatus() {
    Order order = Order.create("customer-1");
    order.cancel();
    assertEquals(Order.Status.CANCELLED, order.getStatus());
  }

  @Test
  void modifyCancelledOrder_throwsDomainRule() {
    Order order = Order.create("customer-1");
    order.cancel();

    assertThrows(
        DomainRuleException.class,
        () -> order.addItem("product-a", 1, new Money(new BigDecimal("10.00"))));
  }
}
