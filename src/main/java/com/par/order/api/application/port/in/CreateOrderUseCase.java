package com.par.order.api.application.port.in;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface CreateOrderUseCase {

  record ItemCommand(String productId, int quantity, BigDecimal unitPrice) {}

  record Command(String customerId, List<ItemCommand> items) {}

  record Result(UUID orderId, String status, BigDecimal total) {}

  Result execute(Command command);
}
