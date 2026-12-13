package com.par.order.api.application.port.out;

import com.par.order.api.domain.model.Order;
import java.util.Optional;
import java.util.UUID;

public interface OrderRepositoryPort {
  Order save(Order order);

  Optional<Order> findById(UUID id);
}
