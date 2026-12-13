package com.par.order.api.application.port.in;

import java.math.BigDecimal;
import java.util.UUID;

public interface ConfirmOrderUseCase {

  record Result(UUID orderId, String status, BigDecimal total) {}

  Result execute(UUID orderId);
}
