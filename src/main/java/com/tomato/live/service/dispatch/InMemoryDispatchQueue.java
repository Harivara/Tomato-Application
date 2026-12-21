package com.tomato.live.service.dispatch;

import java.util.Optional;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "tomato.redis.enabled", havingValue = "false", matchIfMissing = true)
public class InMemoryDispatchQueue implements DispatchQueue {

  private final BlockingQueue<String> queue = new LinkedBlockingQueue<>();

  @Override
  public void enqueue(String orderId) {
    queue.offer(orderId);
  }

  @Override
  public Optional<String> poll() {
    return Optional.ofNullable(queue.poll());
  }
}
