package com.tomato.live.api;

import com.tomato.live.api.dto.Dtos.CreateOrderRequest;
import com.tomato.live.api.dto.Dtos.OrderResponse;
import com.tomato.live.api.dto.Dtos.StatusUpdateRequest;
import com.tomato.live.api.dto.Dtos.TrackingEvent;
import com.tomato.live.domain.FoodOrder;
import com.tomato.live.security.SecurityUtils;
import com.tomato.live.security.UserPrincipal;
import com.tomato.live.service.location.LocationStore;
import com.tomato.live.service.order.OrderService;
import com.tomato.live.service.tracking.TrackingHub;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

  private final OrderService orderService;
  private final TrackingHub trackingHub;
  private final LocationStore locationStore;

  public OrderController(
      OrderService orderService, TrackingHub trackingHub, LocationStore locationStore) {
    this.orderService = orderService;
    this.trackingHub = trackingHub;
    this.locationStore = locationStore;
  }

  @PostMapping
  public OrderResponse create(
      @RequestHeader("Idempotency-Key") String idempotencyKey,
      @Valid @RequestBody CreateOrderRequest request) {
    return orderService.create(SecurityUtils.currentUser(), idempotencyKey, request);
  }

  @GetMapping("/{id}")
  public OrderResponse get(@PathVariable String id) {
    return orderService.get(SecurityUtils.currentUser(), id);
  }

  @PostMapping("/{id}/status")
  public OrderResponse status(
      @PathVariable String id, @Valid @RequestBody StatusUpdateRequest request) {
    return orderService.updateStatus(SecurityUtils.currentUser(), id, request);
  }

  @GetMapping(path = "/{id}/track", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
  public SseEmitter track(@PathVariable String id) {
    UserPrincipal user = SecurityUtils.currentUser();
    FoodOrder order = orderService.requireVisibleOrder(user, id);
    SseEmitter emitter = trackingHub.subscribe(id);

    Double lat = null;
    Double lng = null;
    if (order.getRiderId() != null) {
      var loc = locationStore.get(order.getRiderId());
      if (loc.isPresent()) {
        lat = loc.get().lat();
        lng = loc.get().lng();
      }
    }
    trackingHub.publish(
        id,
        new TrackingEvent(
            order.getId(),
            order.getStatus(),
            order.getRiderId(),
            lat,
            lng,
            order.getEtaSeconds()));
    return emitter;
  }
}
