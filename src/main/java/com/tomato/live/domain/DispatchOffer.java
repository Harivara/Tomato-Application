package com.tomato.live.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "dispatch_offers")
public class DispatchOffer {

  @Id
  private String id;

  @Column(name = "order_id", nullable = false)
  private String orderId;

  @Column(name = "rider_id", nullable = false)
  private String riderId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private OfferStatus status;

  @Column(name = "expires_at", nullable = false)
  private Instant expiresAt;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  protected DispatchOffer() {}

  public DispatchOffer(String id, String orderId, String riderId, Instant expiresAt) {
    this.id = id;
    this.orderId = orderId;
    this.riderId = riderId;
    this.status = OfferStatus.PENDING;
    this.expiresAt = expiresAt;
    this.createdAt = Instant.now();
  }

  public String getId() {
    return id;
  }

  public String getOrderId() {
    return orderId;
  }

  public String getRiderId() {
    return riderId;
  }

  public OfferStatus getStatus() {
    return status;
  }

  public Instant getExpiresAt() {
    return expiresAt;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public boolean isExpired(Instant now) {
    return status == OfferStatus.PENDING && !expiresAt.isAfter(now);
  }

  public void accept() {
    this.status = OfferStatus.ACCEPTED;
  }

  public void expire() {
    this.status = OfferStatus.EXPIRED;
  }

  public void supersede() {
    this.status = OfferStatus.SUPERSEDED;
  }
}
