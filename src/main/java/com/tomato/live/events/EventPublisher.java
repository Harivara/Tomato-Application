package com.tomato.live.events;

public interface EventPublisher {

  void publish(String topic, DomainEvent event);
}
