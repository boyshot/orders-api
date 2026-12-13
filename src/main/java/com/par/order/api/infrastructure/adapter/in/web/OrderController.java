package com.par.order.api.infrastructure.adapter.in.web;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.par.order.api.application.port.in.ConfirmOrderUseCase;
import com.par.order.api.application.port.in.CreateOrderUseCase;
import com.par.order.api.application.port.in.GetOrderUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

  private final CreateOrderUseCase createUseCase;
  private final ConfirmOrderUseCase confirmUseCase;
  private final GetOrderUseCase getUseCase;

  public OrderController(
      CreateOrderUseCase createUseCase,
      ConfirmOrderUseCase confirmUseCase,
      GetOrderUseCase getUseCase) {
    this.createUseCase = createUseCase;
    this.confirmUseCase = confirmUseCase;
    this.getUseCase = getUseCase;
  }

  // ── DTOs ──────────────────────────────────────────────────────────────

  public record ItemRequest(
      @NotBlank String productId,
      @Positive int quantity,
      @NotNull @Positive BigDecimal unitPrice) {}

  public record CreateOrderRequest(
      @NotBlank String customerId, @JsonAlias("itens") List<@Valid ItemRequest> items) {}

  public record OrderSummaryResponse(UUID orderId, String status, BigDecimal total) {}

  public record ItemDetailResponse(
      String productId, int quantity, BigDecimal unitPrice, BigDecimal subtotal) {}

  public record OrderDetailResponse(
      UUID orderId,
      String customerId,
      String status,
      BigDecimal total,
      List<ItemDetailResponse> items) {}

  // ── Endpoints ─────────────────────────────────────────────────────────

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public OrderSummaryResponse create(@Valid @RequestBody CreateOrderRequest request) {
    List<CreateOrderUseCase.ItemCommand> items =
        request.items() == null
            ? List.of()
            : request.items().stream()
                .map(
                    i ->
                        new CreateOrderUseCase.ItemCommand(
                            i.productId(), i.quantity(), i.unitPrice()))
                .toList();
    var result = createUseCase.execute(new CreateOrderUseCase.Command(request.customerId(), items));
    return new OrderSummaryResponse(result.orderId(), result.status(), result.total());
  }

  @PostMapping("/{orderId}/confirm")
  public OrderSummaryResponse confirm(@PathVariable UUID orderId) {
    var result = confirmUseCase.execute(orderId);
    return new OrderSummaryResponse(result.orderId(), result.status(), result.total());
  }

  @GetMapping("/{orderId}")
  public OrderDetailResponse get(@PathVariable UUID orderId) {
    var result = getUseCase.execute(orderId);
    List<ItemDetailResponse> items =
        result.items().stream()
            .map(
                i ->
                    new ItemDetailResponse(
                        i.productId(), i.quantity(), i.unitPrice(), i.subtotal()))
            .toList();
    return new OrderDetailResponse(
        result.orderId(), result.customerId(), result.status(), result.total(), items);
  }
}
