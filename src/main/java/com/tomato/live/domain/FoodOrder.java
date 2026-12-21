package com.tomato.live.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "orders")
public class FoodOrder {

  @Id
  private String id;

  @Column(name = "customer_id", nullable = false)
  private String customerId;

  @Column(name = "restaurant_id", nullable = false)
  private String restaurantId;

  @Column(name = "rider_id")
  private String riderId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private OrderStatus status;

  @Column(nullable = false, precision = 12, scale = 2)
  private BigDecimal total;

  @Column(nullable = false)
  private boolean paid;

  @Column(name = "restaurant_lat", nullable = false)
  private double restaurantLat;

  @Column(name = "restaurant_lng", nullable = false)
  private double restaurantLng;

  @Column(name = "delivery_lat", nullable = false)
  private double deliveryLat;

  @Column(name = "delivery_lng", nullable = false)
  private double deliveryLng;

  @Column(name = "idempotency_key", length = 120)
  private String idempotencyKey;

  @Column(name = "cancel_reason")
  private String cancelReason;

  @Column(name = "eta_seconds")
  private Integer etaSeconds;

  @Version
  private Long version;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected FoodOrder() {}

  public FoodOrder(
      String id,
      String customerId,
      String restaurantId,
      BigDecimal total,
      double restaurantLat,
      double restaurantLng,
      double deliveryLat,
      double deliveryLng,
      String idempotencyKey) {
    this.id = id;
    this.customerId = customerId;
    this.restaurantId = restaurantId;
    this.total = total;
    this.restaurantLat = restaurantLat;
    this.restaurantLng = restaurantLng;
    this.deliveryLat = deliveryLat;
    this.deliveryLng = deliveryLng;
    this.idempotencyKey = idempotencyKey;
    this.status = OrderStatus.PLACED;
    this.paid = false;
    Instant now = Instant.now();
    this.createdAt = now;
    this.updatedAt = now;
  }

  public String getId() {
    return id;
  }

  public String getCustomerId() {
    return customerId;
  }

  public String getRestaurantId() {
    return restaurantId;
  }

  public String getRiderId() {
    return riderId;
  }

  public OrderStatus getStatus() {
    return status;
  }

  public BigDecimal getTotal() {
    return total;
  }

  public boolean isPaid() {
    return paid;
  }

  public double getRestaurantLat() {
    return restaurantLat;
  }

  public double getRestaurantLng() {
    return restaurantLng;
  }

  public double getDeliveryLat() {
    return deliveryLat;
  }

  public double getDeliveryLng() {
    return deliveryLng;
  }

  public String getIdempotencyKey() {
    return idempotencyKey;
  }

  public String getCancelReason() {
    return cancelReason;
  }

  public Integer getEtaSeconds() {
    return etaSeconds;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }

  public void markPaid() {
    this.paid = true;
    touch();
  }

  public void assignRider(String riderId) {
    this.riderId = riderId;
    touch();
  }

  public void clearRider() {
    this.riderId = null;
    touch();
  }

  public void setEtaSeconds(Integer etaSeconds) {
    this.etaSeconds = etaSeconds;
    touch();
  }

  public void transitionTo(OrderStatus next) {
    if (!status.canTransitionTo(next)) {
      throw new IllegalStateException("Illegal transition from " + status + " to " + next);
    }
    this.status = next;
    touch();
  }

  public void cancel(String reason) {
    transitionTo(OrderStatus.CANCELLED);
    this.cancelReason = reason;
  }

  private void touch() {
    this.updatedAt = Instant.now();
  }
}
