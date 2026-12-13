package com.par.order.api.application.port.out;

import com.par.order.api.domain.model.Order;

public interface OrderEventPort {
  void publishOrderConfirmed(Order order);
}
