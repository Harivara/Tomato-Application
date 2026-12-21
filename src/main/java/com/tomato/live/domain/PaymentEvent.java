package com.tomato.live.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "payment_events")
public class PaymentEvent {

  @Id
  private String id;

  @Column(name = "order_id", nullable = false)
  private String orderId;

  @Column(nullable = false, precision = 12, scale = 2)
  private BigDecimal amount;

  @Column(name = "processed_at", nullable = false)
  private Instant processedAt;

  protected PaymentEvent() {}

  public PaymentEvent(String id, String orderId, BigDecimal amount) {
    this.id = id;
    this.orderId = orderId;
    this.amount = amount;
    this.processedAt = Instant.now();
  }

  public String getId() {
    return id;
  }

  public String getOrderId() {
    return orderId;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public Instant getProcessedAt() {
    return processedAt;
  }
}
