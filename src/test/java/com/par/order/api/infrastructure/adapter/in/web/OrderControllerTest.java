package com.par.order.api.infrastructure.adapter.in.web;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.par.order.api.application.port.in.ConfirmOrderUseCase;
import com.par.order.api.application.port.in.CreateOrderUseCase;
import com.par.order.api.application.port.in.GetOrderUseCase;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class OrderControllerTest {

  @Test
  void create_mapsRequestAndResult() {
    UUID orderId = UUID.randomUUID();
    AtomicReference<CreateOrderUseCase.Command> command = new AtomicReference<>();
    OrderController controller =
        new OrderController(
            request -> {
              command.set(request);
              return new CreateOrderUseCase.Result(orderId, "DRAFT", new BigDecimal("25.00"));
            },
            orderIdValue -> null,
            orderIdValue -> null);

    var response =
        controller.create(
            new OrderController.CreateOrderRequest(
                "customer-1",
                List.of(new OrderController.ItemRequest("product-1", 2, new BigDecimal("12.50")))));

    assertEquals("customer-1", command.get().customerId());
    assertEquals(
        new CreateOrderUseCase.ItemCommand("product-1", 2, new BigDecimal("12.50")),
        command.get().items().get(0));
    assertEquals(orderId, response.orderId());
    assertEquals("DRAFT", response.status());
    assertEquals(new BigDecimal("25.00"), response.total());
  }

  @Test
  void create_withoutItems_sendsEmptyList() {
    AtomicReference<CreateOrderUseCase.Command> command = new AtomicReference<>();
    OrderController controller =
        new OrderController(
            request -> {
              command.set(request);
              return new CreateOrderUseCase.Result(UUID.randomUUID(), "DRAFT", BigDecimal.ZERO);
            },
            orderId -> null,
            orderId -> null);

    controller.create(new OrderController.CreateOrderRequest("customer-1", null));

    assertEquals(List.of(), command.get().items());
  }

  @Test
  void confirm_mapsResult() {
    UUID orderId = UUID.randomUUID();
    OrderController controller =
        new OrderController(
            command -> null,
            id -> new ConfirmOrderUseCase.Result(id, "CONFIRMED", new BigDecimal("25.00")),
            id -> null);

    var response = controller.confirm(orderId);

    assertEquals(orderId, response.orderId());
    assertEquals("CONFIRMED", response.status());
    assertEquals(new BigDecimal("25.00"), response.total());
  }

  @Test
  void get_mapsOrderAndItems() {
    UUID orderId = UUID.randomUUID();
    OrderController controller =
        new OrderController(
            command -> null,
            id -> null,
            id ->
                new GetOrderUseCase.Result(
                    id,
                    "customer-1",
                    "DRAFT",
                    new BigDecimal("25.00"),
                    List.of(
                        new GetOrderUseCase.ItemResult(
                            "product-1", 2, new BigDecimal("12.50"), new BigDecimal("25.00")))));

    var response = controller.get(orderId);

    assertEquals(orderId, response.orderId());
    assertEquals("customer-1", response.customerId());
    assertEquals("DRAFT", response.status());
    assertEquals(new BigDecimal("25.00"), response.total());
    assertEquals(
        new OrderController.ItemDetailResponse(
            "product-1", 2, new BigDecimal("12.50"), new BigDecimal("25.00")),
        response.items().get(0));
  }
}
