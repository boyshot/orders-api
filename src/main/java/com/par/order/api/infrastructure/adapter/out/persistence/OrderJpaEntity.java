package com.par.order.api.infrastructure.adapter.out.persistence;

import com.par.order.api.domain.model.Order;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "orders")
public class OrderJpaEntity {

  @Id
  @Column(nullable = false, updatable = false)
  private UUID id;

  @Column(name = "customer_id", nullable = false)
  private String customerId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private Order.Status status;

  @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
  @JoinColumn(name = "order_id", nullable = false)
  private List<OrderItemJpaEntity> items = new ArrayList<>();

  protected OrderJpaEntity() {}

  public OrderJpaEntity(
      UUID id, String customerId, Order.Status status, List<OrderItemJpaEntity> items) {
    this.id = id;
    this.customerId = customerId;
    this.status = status;
    this.items = new ArrayList<>(items);
  }

  public UUID getId() {
    return id;
  }

  public String getCustomerId() {
    return customerId;
  }

  public Order.Status getStatus() {
    return status;
  }

  public List<OrderItemJpaEntity> getItems() {
    return items;
  }
}
