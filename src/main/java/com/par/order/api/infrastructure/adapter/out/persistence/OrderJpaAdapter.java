package com.par.order.api.infrastructure.adapter.out.persistence;

import com.par.order.api.application.port.out.OrderRepositoryPort;
import com.par.order.api.domain.model.Money;
import com.par.order.api.domain.model.Order;
import com.par.order.api.domain.model.OrderItem;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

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
    List<OrderItemJpaEntity> items =
        order.getItems().stream()
            .map(
                item ->
                    new OrderItemJpaEntity(
                        item.productId(), item.quantity(), item.unitPrice().value()))
            .toList();
    return new OrderJpaEntity(order.getId(), order.getCustomerId(), order.getStatus(), items);
  }

  private Order toDomain(OrderJpaEntity entity) {
    List<OrderItem> items =
        entity.getItems().stream()
            .map(
                item ->
                    new OrderItem(
                        item.getProductId(), item.getQuantity(), new Money(item.getUnitPrice())))
            .toList();
    return Order.restore(entity.getId(), entity.getCustomerId(), items, entity.getStatus());
  }
}
