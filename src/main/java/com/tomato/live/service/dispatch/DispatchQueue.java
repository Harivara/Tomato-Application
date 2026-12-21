package com.tomato.live.service.dispatch;

import java.util.Optional;

public interface DispatchQueue {

  void enqueue(String orderId);

  Optional<String> poll();
}
