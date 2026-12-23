package com.tomato.live.events;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Local/dev publisher when Kafka is off — keeps the event contract without brokers. */
@Component
@ConditionalOnProperty(name = "tomato.kafka.enabled", havingValue = "false", matchIfMissing = true)
public class LoggingEventPublisher implements EventPublisher {

  private static final Logger log = LoggerFactory.getLogger(LoggingEventPublisher.class);

  @Override
  public void publish(String topic, DomainEvent event) {
    log.info(
        "operation=publishEvent feature=tomato-ui-kafka-docs status=exit topic={} type={} aggregateId={}",
        topic,
        event.type(),
        event.aggregateId());
  }
}
