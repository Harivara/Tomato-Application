package com.tomato.live.service.order;

import com.tomato.live.api.dto.Dtos.CreateOrderRequest;
import com.tomato.live.api.dto.Dtos.OrderResponse;
import com.tomato.live.api.dto.Dtos.StatusUpdateRequest;
import com.tomato.live.api.dto.Dtos.TrackingEvent;
import com.tomato.live.api.error.ApiException;
import com.tomato.live.config.TomatoProperties;
import com.tomato.live.domain.Actor;
import com.tomato.live.domain.FoodOrder;
import com.tomato.live.domain.OrderStatus;
import com.tomato.live.domain.Role;
import com.tomato.live.events.DomainEvent;
import com.tomato.live.events.EventPublisher;
import com.tomato.live.repository.ActorRepository;
import com.tomato.live.repository.OrderRepository;
import com.tomato.live.security.UserPrincipal;
import com.tomato.live.service.dispatch.DispatchQueue;
import com.tomato.live.service.location.LocationStore;
import com.tomato.live.service.location.RiderLocation;
import com.tomato.live.service.tracking.TrackingHub;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {

  private final OrderRepository orderRepository;
  private final ActorRepository actorRepository;
  private final DispatchQueue dispatchQueue;
  private final TrackingHub trackingHub;
  private final LocationStore locationStore;
  private final EtaCalculator etaCalculator;
  private final EventPublisher eventPublisher;
  private final TomatoProperties properties;

  public OrderService(
      OrderRepository orderRepository,
      ActorRepository actorRepository,
      DispatchQueue dispatchQueue,
      TrackingHub trackingHub,
      LocationStore locationStore,
      EtaCalculator etaCalculator,
      EventPublisher eventPublisher,
      TomatoProperties properties) {
    this.orderRepository = orderRepository;
    this.actorRepository = actorRepository;
    this.dispatchQueue = dispatchQueue;
    this.trackingHub = trackingHub;
    this.locationStore = locationStore;
    this.etaCalculator = etaCalculator;
    this.eventPublisher = eventPublisher;
    this.properties = properties;
  }

  @Transactional
  public OrderResponse create(UserPrincipal user, String idempotencyKey, CreateOrderRequest req) {
    if (user.getRole() != Role.CUSTOMER && user.getRole() != Role.ADMIN) {
      throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Only customers can create orders");
    }
    if (idempotencyKey == null || idempotencyKey.isBlank()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "MISSING_HEADER", "Idempotency-Key is required");
    }

    return orderRepository
        .findByCustomerIdAndIdempotencyKey(user.getId(), idempotencyKey)
        .map(OrderResponse::from)
        .orElseGet(() -> createNew(user.getId(), idempotencyKey, req));
  }

  private OrderResponse createNew(String customerId, String idempotencyKey, CreateOrderRequest req) {
    Actor restaurant =
        actorRepository
            .findById(req.restaurantId())
            .filter(a -> a.getRole() == Role.RESTAURANT)
            .orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Restaurant not found"));

    FoodOrder order =
        new FoodOrder(
            UUID.randomUUID().toString(),
            customerId,
            restaurant.getId(),
            req.total(),
            req.restaurantLat(),
            req.restaurantLng(),
            req.deliveryLat(),
            req.deliveryLng(),
            idempotencyKey);
    orderRepository.save(order);
    publishTracking(order);
    eventPublisher.publish(
        properties.getKafka().getTopics().getOrderEvents(),
        DomainEvent.of(
            "order.created",
            order.getId(),
            Map.of(
                "status", order.getStatus().name(),
                "customerId", order.getCustomerId(),
                "restaurantId", order.getRestaurantId(),
                "total", order.getTotal())));
    return OrderResponse.from(order);
  }

  @Transactional(readOnly = true)
  public OrderResponse get(UserPrincipal user, String orderId) {
    FoodOrder order = requireVisibleOrder(user, orderId);
    return OrderResponse.from(order);
  }

  @Transactional
  public OrderResponse updateStatus(UserPrincipal user, String orderId, StatusUpdateRequest req) {
    FoodOrder order =
        orderRepository
            .findByIdForUpdate(orderId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Order not found"));

    authorizeStatusChange(user, order, req.status());

    if (req.status() == OrderStatus.ACCEPTED && !order.isPaid()) {
      throw new ApiException(
          HttpStatus.CONFLICT, "PAYMENT_REQUIRED", "Order can be accepted only after payment succeeds");
    }

    try {
      if (req.status() == OrderStatus.CANCELLED) {
        order.cancel(req.reason() == null ? "cancelled" : req.reason());
        releaseRiderIfNeeded(order);
      } else {
        order.transitionTo(req.status());
      }
    } catch (IllegalStateException ex) {
      throw new ApiException(HttpStatus.CONFLICT, "ILLEGAL_TRANSITION", ex.getMessage());
    }

    if (req.status() == OrderStatus.READY) {
      triggerDispatch(order.getId());
    }

    if (req.status() == OrderStatus.DELIVERED || req.status() == OrderStatus.CANCELLED) {
      releaseRiderIfNeeded(order);
    }

    orderRepository.save(order);
    publishTracking(order);
    eventPublisher.publish(
        properties.getKafka().getTopics().getOrderEvents(),
        DomainEvent.of(
            "order.status_changed",
            order.getId(),
            Map.of("status", order.getStatus().name(), "paid", order.isPaid())));
    return OrderResponse.from(order);
  }

  private void triggerDispatch(String orderId) {
    DomainEvent ready =
        DomainEvent.of("order.ready", orderId, Map.of("status", OrderStatus.READY.name()));
    eventPublisher.publish(properties.getKafka().getTopics().getDispatchReady(), ready);
    eventPublisher.publish(properties.getKafka().getTopics().getOrderEvents(), ready);
    // Without Kafka consumers, enqueue locally so dispatch still works in-process.
    if (!properties.getKafka().isEnabled()) {
      dispatchQueue.enqueue(orderId);
    }
  }

  private void releaseRiderIfNeeded(FoodOrder order) {
    if (order.getRiderId() == null) {
      return;
    }
    actorRepository
        .findByIdForUpdate(order.getRiderId())
        .ifPresent(
            rider -> {
              rider.decrementActiveOrders();
              actorRepository.save(rider);
            });
  }

  private void authorizeStatusChange(UserPrincipal user, FoodOrder order, OrderStatus next) {
    Role role = user.getRole();
    if (role == Role.ADMIN) {
      return;
    }
    if (next == OrderStatus.CANCELLED) {
      if (role == Role.CUSTOMER && order.getCustomerId().equals(user.getId())) {
        return;
      }
      if (role == Role.RESTAURANT && order.getRestaurantId().equals(user.getId())) {
        return;
      }
      throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Cannot cancel this order");
    }
    if (role == Role.RESTAURANT && order.getRestaurantId().equals(user.getId())) {
      if (next == OrderStatus.ACCEPTED || next == OrderStatus.READY) {
        return;
      }
    }
    if (role == Role.RIDER && user.getId().equals(order.getRiderId())) {
      if (next == OrderStatus.PICKED_UP || next == OrderStatus.DELIVERED) {
        return;
      }
    }
    throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Illegal status change for role");
  }

  public FoodOrder requireVisibleOrder(UserPrincipal user, String orderId) {
    FoodOrder order =
        orderRepository
            .findById(orderId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Order not found"));
    Role role = user.getRole();
    if (role == Role.ADMIN
        || order.getCustomerId().equals(user.getId())
        || order.getRestaurantId().equals(user.getId())
        || (order.getRiderId() != null && order.getRiderId().equals(user.getId()))) {
      return order;
    }
    throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Not allowed to view order");
  }

  public void publishTracking(FoodOrder order) {
    Double lat = null;
    Double lng = null;
    Integer eta = order.getEtaSeconds();
    if (order.getRiderId() != null) {
      RiderLocation loc = locationStore.get(order.getRiderId()).orElse(null);
      if (loc != null) {
        lat = loc.lat();
        lng = loc.lng();
        eta =
            etaCalculator.etaSeconds(
                loc.lat(), loc.lng(), order.getDeliveryLat(), order.getDeliveryLng());
        order.setEtaSeconds(eta);
      }
    }
    trackingHub.publish(
        order.getId(),
        new TrackingEvent(order.getId(), order.getStatus(), order.getRiderId(), lat, lng, eta));
  }
}
