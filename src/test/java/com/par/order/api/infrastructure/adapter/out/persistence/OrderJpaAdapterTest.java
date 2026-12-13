package com.par.order.api.infrastructure.adapter.out.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.par.order.api.domain.model.Money;
import com.par.order.api.domain.model.Order;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class OrderJpaAdapterTest {

  @Autowired private OrderJpaAdapter adapter;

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
