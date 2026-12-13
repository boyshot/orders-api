package com.par.order.api.infrastructure.adapter.config;

import com.par.order.api.application.OrderApplicationService;
import com.par.order.api.application.port.in.GetOrderUseCase;
import com.par.order.api.application.port.out.OrderEventPort;
import com.par.order.api.application.port.out.OrderRepositoryPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OrderConfig {

  @Bean
  public OrderApplicationService orderApplicationService(
      OrderRepositoryPort repositoryPort, OrderEventPort eventPort) {
    return new OrderApplicationService(repositoryPort, eventPort);
  }

  @Bean
  public GetOrderUseCase getOrderUseCase(OrderApplicationService service) {
    return service::get;
  }
}
