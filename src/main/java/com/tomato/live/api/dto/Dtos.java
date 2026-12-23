package com.tomato.live.api.dto;

import com.tomato.live.domain.FoodOrder;
import com.tomato.live.domain.OrderStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.List;

public final class Dtos {

  private Dtos() {}

  public record CreateOrderRequest(
      @NotBlank String restaurantId,
      @NotNull @DecimalMin("0.01") BigDecimal total,
      @NotNull Double restaurantLat,
      @NotNull Double restaurantLng,
      @NotNull Double deliveryLat,
      @NotNull Double deliveryLng) {}

  public record OrderResponse(
      String id,
      OrderStatus status,
      BigDecimal total,
      boolean paid,
      String customerId,
      String restaurantId,
      String riderId,
      Integer etaSeconds) {

    public static OrderResponse from(FoodOrder order) {
      return new OrderResponse(
          order.getId(),
          order.getStatus(),
          order.getTotal(),
          order.isPaid(),
          order.getCustomerId(),
          order.getRestaurantId(),
          order.getRiderId(),
          order.getEtaSeconds());
    }
  }

  public record StatusUpdateRequest(@NotNull OrderStatus status, String reason) {}

  public record LocationUpdateRequest(@NotNull Double lat, @NotNull Double lng) {}

  public record OfferView(String offer_id, String order_id) {}

  public record OffersResponse(List<OfferView> offers) {}

  public record EvalActorsRequest(
      @NotNull Integer riders,
      @NotNull Integer restaurants,
      @NotNull Integer customers,
      @NotNull Near near,
      Integer rider_capacity) {}

  public record Near(@NotNull Double lat, @NotNull Double lng) {}

  public record ActorToken(String id, String token) {}

  public record RiderToken(String id, String token, int capacity) {}

  public record EvalActorsResponse(
      List<RiderToken> riders, List<ActorToken> restaurants, List<ActorToken> customers) {}

  public record PaymentWebhookRequest(String id, String type, PaymentData data) {}

  public record PaymentData(String order_id, BigDecimal amount) {}

  public record SupportAskRequest(@NotBlank String question, String orderId) {}

  public record SupportAskResponse(String answer, String delayReason) {}

  public record TrackingEvent(
      String orderId,
      OrderStatus status,
      String riderId,
      Double riderLat,
      Double riderLng,
      Integer etaSeconds) {}

  public record LoginRequest(@NotBlank String username, @NotBlank String password) {}

  public record LoginResponse(
      String token, String id, String displayName, String role, Integer capacity) {}

  public record MeResponse(
      String id, String displayName, String role, Integer capacity, boolean online) {}

  public record RestaurantView(String id, String displayName) {}
}
