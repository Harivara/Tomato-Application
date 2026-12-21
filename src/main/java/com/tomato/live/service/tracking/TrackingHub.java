package com.tomato.live.service.tracking;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Component
public class TrackingHub {

  private final Map<String, List<SseEmitter>> emitters = new ConcurrentHashMap<>();
  private final ObjectMapper objectMapper;

  public TrackingHub(ObjectMapper objectMapper) {
    this.objectMapper = objectMapper;
  }

  public SseEmitter subscribe(String orderId) {
    SseEmitter emitter = new SseEmitter(0L);
    emitters.computeIfAbsent(orderId, id -> new CopyOnWriteArrayList<>()).add(emitter);
    emitter.onCompletion(() -> remove(orderId, emitter));
    emitter.onTimeout(() -> remove(orderId, emitter));
    emitter.onError(ex -> remove(orderId, emitter));
    return emitter;
  }

  public void publish(String orderId, Object payload) {
    List<SseEmitter> list = emitters.get(orderId);
    if (list == null || list.isEmpty()) {
      return;
    }
    String json;
    try {
      json = objectMapper.writeValueAsString(payload);
    } catch (IOException e) {
      return;
    }
    for (SseEmitter emitter : list) {
      try {
        emitter.send(SseEmitter.event().name("tracking").data(json));
      } catch (Exception ex) {
        remove(orderId, emitter);
      }
    }
  }

  private void remove(String orderId, SseEmitter emitter) {
    List<SseEmitter> list = emitters.get(orderId);
    if (list != null) {
      list.remove(emitter);
      if (list.isEmpty()) {
        emitters.remove(orderId, list);
      }
    }
  }
}
