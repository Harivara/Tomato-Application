package com.tomato.live.service.dispatch;

import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "tomato.redis.enabled", havingValue = "true")
public class RedisDispatchQueue implements DispatchQueue {

  static final String QUEUE_KEY = "dispatch:queue";

  private final StringRedisTemplate redis;

  public RedisDispatchQueue(StringRedisTemplate redis) {
    this.redis = redis;
  }

  @Override
  public void enqueue(String orderId) {
    redis.opsForList().rightPush(QUEUE_KEY, orderId);
  }

  @Override
  public Optional<String> poll() {
    return Optional.ofNullable(redis.opsForList().leftPop(QUEUE_KEY));
  }
}
