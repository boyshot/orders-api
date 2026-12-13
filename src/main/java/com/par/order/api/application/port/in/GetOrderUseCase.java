package com.par.order.api.application.port.in;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface GetOrderUseCase {

  record ItemResult(String productId, int quantity, BigDecimal unitPrice, BigDecimal subtotal) {}

  record Result(
      UUID orderId, String customerId, String status, BigDecimal total, List<ItemResult> items) {}

  Result execute(UUID orderId);
}
