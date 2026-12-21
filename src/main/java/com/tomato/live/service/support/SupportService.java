package com.tomato.live.service.support;

import com.tomato.live.api.dto.Dtos.SupportAskRequest;
import com.tomato.live.api.dto.Dtos.SupportAskResponse;
import com.tomato.live.api.error.ApiException;
import com.tomato.live.domain.FoodOrder;
import com.tomato.live.domain.OrderStatus;
import com.tomato.live.domain.Role;
import com.tomato.live.repository.OrderRepository;
import com.tomato.live.security.UserPrincipal;
import com.tomato.live.service.location.Haversine;
import com.tomato.live.service.location.LocationStore;
import com.tomato.live.service.location.RiderLocation;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Grounded support: answers only from tool-like lookups against real order/location data. Never invents status.
 */
@Service
public class SupportService {

  private final OrderRepository orderRepository;
  private final LocationStore locationStore;

  public SupportService(OrderRepository orderRepository, LocationStore locationStore) {
    this.orderRepository = orderRepository;
    this.locationStore = locationStore;
  }

  @Transactional(readOnly = true)
  public SupportAskResponse ask(UserPrincipal user, SupportAskRequest req) {
    String q = req.question().toLowerCase(Locale.ROOT);
    FoodOrder order = resolveOrder(user, req.orderId(), q);

    if (q.contains("where") || q.contains("location") || q.contains("track")) {
      return whereIsMyOrder(order);
    }
    if (q.contains("late") || q.contains("delay") || q.contains("why")) {
      return whyIsItLate(order);
    }
    return new SupportAskResponse(
        "I can answer 'where is my order?' or 'why is it late?' using live order data. Current status: "
            + order.getStatus()
            + ".",
        classifyDelay(order));
  }

  private FoodOrder resolveOrder(UserPrincipal user, String orderId, String question) {
    if (orderId == null || orderId.isBlank()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "orderId is required");
    }
    FoodOrder order =
        orderRepository
            .findById(orderId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Order not found"));

    if (user.getRole() == Role.ADMIN
        || order.getCustomerId().equals(user.getId())
        || order.getRestaurantId().equals(user.getId())
        || (order.getRiderId() != null && order.getRiderId().equals(user.getId()))) {
      return order;
    }
    throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Not allowed to ask about this order");
  }

  private SupportAskResponse whereIsMyOrder(FoodOrder order) {
    StringBuilder answer = new StringBuilder();
    answer.append("Order ").append(order.getId()).append(" status is ").append(order.getStatus()).append(".");
    if (order.getRiderId() == null) {
      answer.append(" No rider is assigned yet.");
    } else {
      answer.append(" Assigned rider: ").append(order.getRiderId()).append(".");
      RiderLocation loc = locationStore.get(order.getRiderId()).orElse(null);
      if (loc != null) {
        answer
            .append(" Rider last seen at lat=")
            .append(loc.lat())
            .append(", lng=")
            .append(loc.lng())
            .append(".");
      } else {
        answer.append(" Rider location is not currently available.");
      }
    }
    if (order.getEtaSeconds() != null) {
      answer.append(" ETA about ").append(order.getEtaSeconds()).append(" seconds.");
    }
    return new SupportAskResponse(answer.toString(), classifyDelay(order));
  }

  private SupportAskResponse whyIsItLate(FoodOrder order) {
    String reason = classifyDelay(order);
    String answer =
        "Based on order data, delay classification is '"
            + reason
            + "'. Current status is "
            + order.getStatus()
            + " (not invented).";
    return new SupportAskResponse(answer, reason);
  }

  /** Ops delay classifier grounded in timestamps / assignment / distance. */
  public String classifyDelay(FoodOrder order) {
    long ageMinutes = Duration.between(order.getCreatedAt(), Instant.now()).toMinutes();
    if (order.getStatus() == OrderStatus.CANCELLED) {
      return "CANCELLED";
    }
    if (order.getStatus() == OrderStatus.DELIVERED) {
      return "ON_TIME_OR_DELIVERED";
    }
    if (!order.isPaid()) {
      return "AWAITING_PAYMENT";
    }
    if (order.getStatus() == OrderStatus.PLACED && ageMinutes > 10) {
      return "RESTAURANT_ACCEPTANCE_DELAY";
    }
    if (order.getStatus() == OrderStatus.ACCEPTED && ageMinutes > 25) {
      return "KITCHEN_PREP_DELAY";
    }
    if (order.getStatus() == OrderStatus.READY && order.getRiderId() == null) {
      return "DISPATCH_NO_RIDER";
    }
    if (order.getRiderId() != null) {
      RiderLocation loc = locationStore.get(order.getRiderId()).orElse(null);
      if (loc == null) {
        return "RIDER_LOCATION_STALE";
      }
      double remaining =
          Haversine.distanceKm(loc.lat(), loc.lng(), order.getDeliveryLat(), order.getDeliveryLng());
      if (remaining > 5 && ageMinutes > 40) {
        return "TRAFFIC_OR_DISTANCE";
      }
    }
    if (ageMinutes > 45) {
      return "GENERAL_SLA_BREACH";
    }
    return "WITHIN_EXPECTED_WINDOW";
  }
}
