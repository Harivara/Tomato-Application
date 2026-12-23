package com.tomato.live.events;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "tomato.kafka.enabled", havingValue = "true")
public class KafkaEventPublisher implements EventPublisher {

  private static final Logger log = LoggerFactory.getLogger(KafkaEventPublisher.class);

  private final KafkaTemplate<String, String> kafkaTemplate;
  private final ObjectMapper objectMapper;

  public KafkaEventPublisher(KafkaTemplate<String, String> kafkaTemplate, ObjectMapper objectMapper) {
    this.kafkaTemplate = kafkaTemplate;
    this.objectMapper = objectMapper;
  }

  @Override
  public void publish(String topic, DomainEvent event) {
    try {
      String json = objectMapper.writeValueAsString(event);
      kafkaTemplate.send(topic, event.aggregateId(), json);
      log.debug(
          "operation=publishEvent feature=tomato-ui-kafka-docs status=exit topic={} type={} aggregateId={}",
          topic,
          event.type(),
          event.aggregateId());
    } catch (Exception e) {
      log.error(
          "operation=publishEvent feature=tomato-ui-kafka-docs status=error topic={} type={} error={}",
          topic,
          event.type(),
          e.getMessage(),
          e);
      throw new IllegalStateException("Failed to publish event to " + topic, e);
    }
  }
}
