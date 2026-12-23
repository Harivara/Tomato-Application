package com.tomato.live.events;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.live.service.dispatch.DispatchQueue;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Async dispatch path: READY orders are published to Kafka; this consumer enqueues work for the
 * dispatch worker (never inside the HTTP request).
 */
@Component
@ConditionalOnProperty(name = "tomato.kafka.enabled", havingValue = "true")
public class DispatchReadyListener {

  private static final Logger log = LoggerFactory.getLogger(DispatchReadyListener.class);

  private final DispatchQueue dispatchQueue;
  private final ObjectMapper objectMapper;

  public DispatchReadyListener(DispatchQueue dispatchQueue, ObjectMapper objectMapper) {
    this.dispatchQueue = dispatchQueue;
    this.objectMapper = objectMapper;
  }

  @KafkaListener(topics = "${tomato.kafka.topics.dispatch-ready}")
  public void onDispatchReady(String payload) {
    try {
      DomainEvent event = objectMapper.readValue(payload, DomainEvent.class);
      dispatchQueue.enqueue(event.aggregateId());
      log.info(
          "operation=onDispatchReady feature=tomato-ui-kafka-docs status=exit orderId={}",
          event.aggregateId());
    } catch (Exception e) {
      log.error(
          "operation=onDispatchReady feature=tomato-ui-kafka-docs status=error error={}",
          e.getMessage(),
          e);
    }
  }
}
