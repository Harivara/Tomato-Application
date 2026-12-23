package com.tomato.live.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.annotation.EnableKafka;

@Configuration
@EnableKafka
@ConditionalOnProperty(name = "tomato.kafka.enabled", havingValue = "true")
@Import(KafkaAutoConfiguration.class)
public class KafkaConfig {

  @Bean
  NewTopic orderEventsTopic(TomatoProperties properties) {
    return new NewTopic(properties.getKafka().getTopics().getOrderEvents(), 3, (short) 1);
  }

  @Bean
  NewTopic dispatchReadyTopic(TomatoProperties properties) {
    return new NewTopic(properties.getKafka().getTopics().getDispatchReady(), 3, (short) 1);
  }

  @Bean
  NewTopic riderEventsTopic(TomatoProperties properties) {
    return new NewTopic(properties.getKafka().getTopics().getRiderEvents(), 3, (short) 1);
  }

  @Bean
  NewTopic paymentEventsTopic(TomatoProperties properties) {
    return new NewTopic(properties.getKafka().getTopics().getPaymentEvents(), 3, (short) 1);
  }
}
