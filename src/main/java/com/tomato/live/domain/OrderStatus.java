package com.tomato.live.domain;

import java.util.EnumSet;
import java.util.Set;

public enum OrderStatus {
  PLACED,
  ACCEPTED,
  READY,
  PICKED_UP,
  DELIVERED,
  CANCELLED;

  public boolean canTransitionTo(OrderStatus next) {
    return allowedTransitions().contains(next);
  }

  public Set<OrderStatus> allowedTransitions() {
    return switch (this) {
      case PLACED -> EnumSet.of(ACCEPTED, CANCELLED);
      case ACCEPTED -> EnumSet.of(READY, CANCELLED);
      case READY -> EnumSet.of(PICKED_UP, CANCELLED);
      case PICKED_UP -> EnumSet.of(DELIVERED);
      case DELIVERED, CANCELLED -> EnumSet.noneOf(OrderStatus.class);
    };
  }
}
