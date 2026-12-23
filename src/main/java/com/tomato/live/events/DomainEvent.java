package com.tomato.live.events;

import java.time.Instant;
import java.util.Map;

public record DomainEvent(
    String eventId, String type, String aggregateId, Instant occurredAt, Map<String, Object> payload) {

  public static DomainEvent of(String type, String aggregateId, Map<String, Object> payload) {
    return new DomainEvent(
        java.util.UUID.randomUUID().toString(), type, aggregateId, Instant.now(), payload);
  }
}
