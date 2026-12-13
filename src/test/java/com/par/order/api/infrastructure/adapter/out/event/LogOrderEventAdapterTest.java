package com.par.order.api.infrastructure.adapter.out.event;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

import com.par.order.api.domain.model.Money;
import com.par.order.api.domain.model.Order;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class LogOrderEventAdapterTest {

  @Test
  void publishOrderConfirmed_logsOrderDetails() {
    Order order = Order.create("customer-123");
    order.addItem("product-1", 2, new Money(new BigDecimal("45.50")));
    LogOrderEventAdapter adapter = new LogOrderEventAdapter();

    assertDoesNotThrow(() -> adapter.publishOrderConfirmed(order));
  }
}
