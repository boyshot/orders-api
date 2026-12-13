package com.par.order.api.infrastructure.adapter.out.event;

import com.par.order.api.application.port.out.OrderEventPort;
import com.par.order.api.domain.model.Order;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class LogOrderEventAdapter implements OrderEventPort {

  private static final Logger log = LoggerFactory.getLogger(LogOrderEventAdapter.class);

  @Override
  public void publishOrderConfirmed(Order order) {
    log.info(
        "ORDER_CONFIRMED orderId={} customerId={} total={}",
        order.getId(),
        order.getCustomerId(),
        order.calculateTotal().value());
  }
}
