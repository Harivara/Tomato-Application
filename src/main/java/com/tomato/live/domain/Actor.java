package com.tomato.live.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "actors")
public class Actor {

  @Id
  private String id;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private Role role;

  @Column(name = "display_name", nullable = false, length = 120)
  private String displayName;

  @Column(name = "password_hash", nullable = false, length = 200)
  private String passwordHash;

  private Integer capacity;

  @Column(name = "active_orders", nullable = false)
  private int activeOrders;

  @Column(nullable = false)
  private boolean online;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  protected Actor() {}

  public Actor(String id, Role role, String displayName, String passwordHash, Integer capacity) {
    this.id = id;
    this.role = role;
    this.displayName = displayName;
    this.passwordHash = passwordHash;
    this.capacity = capacity;
    this.activeOrders = 0;
    this.online = false;
    this.createdAt = Instant.now();
  }

  public String getId() {
    return id;
  }

  public Role getRole() {
    return role;
  }

  public String getDisplayName() {
    return displayName;
  }

  public String getPasswordHash() {
    return passwordHash;
  }

  public Integer getCapacity() {
    return capacity;
  }

  public int getActiveOrders() {
    return activeOrders;
  }

  public boolean isOnline() {
    return online;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public void setOnline(boolean online) {
    this.online = online;
  }

  public boolean hasCapacity() {
    return capacity != null && activeOrders < capacity;
  }

  public void incrementActiveOrders() {
    activeOrders++;
  }

  public void decrementActiveOrders() {
    if (activeOrders > 0) {
      activeOrders--;
    }
  }
}
