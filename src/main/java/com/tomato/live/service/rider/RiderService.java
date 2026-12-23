package com.tomato.live.service.rider;

import com.tomato.live.api.dto.Dtos.LocationUpdateRequest;
import com.tomato.live.api.dto.Dtos.OfferView;
import com.tomato.live.api.dto.Dtos.OffersResponse;
import com.tomato.live.api.dto.Dtos.OrderResponse;
import com.tomato.live.api.error.ApiException;
import com.tomato.live.config.TomatoProperties;
import com.tomato.live.domain.Actor;
import com.tomato.live.domain.DispatchOffer;
import com.tomato.live.domain.FoodOrder;
import com.tomato.live.domain.OfferStatus;
import com.tomato.live.domain.OrderStatus;
import com.tomato.live.domain.Role;
import com.tomato.live.events.DomainEvent;
import com.tomato.live.events.EventPublisher;
import com.tomato.live.repository.ActorRepository;
import com.tomato.live.repository.DispatchOfferRepository;
import com.tomato.live.repository.OrderRepository;
import com.tomato.live.security.UserPrincipal;
import com.tomato.live.service.location.LocationStore;
import com.tomato.live.service.order.EtaCalculator;
import com.tomato.live.service.order.OrderService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RiderService {

  private final ActorRepository actorRepository;
  private final LocationStore locationStore;
  private final DispatchOfferRepository offerRepository;
  private final OrderRepository orderRepository;
  private final TomatoProperties properties;
  private final OrderService orderService;
  private final EtaCalculator etaCalculator;
  private final EventPublisher eventPublisher;

  public RiderService(
      ActorRepository actorRepository,
      LocationStore locationStore,
      DispatchOfferRepository offerRepository,
      OrderRepository orderRepository,
      TomatoProperties properties,
      OrderService orderService,
      EtaCalculator etaCalculator,
      EventPublisher eventPublisher) {
    this.actorRepository = actorRepository;
    this.locationStore = locationStore;
    this.offerRepository = offerRepository;
    this.orderRepository = orderRepository;
    this.eventPublisher = eventPublisher;
    this.properties = properties;
    this.orderService = orderService;
    this.etaCalculator = etaCalculator;
  }

  @Transactional
  public void updateLocation(UserPrincipal user, String riderId, LocationUpdateRequest req) {
    if (user.getRole() != Role.ADMIN && !user.getId().equals(riderId)) {
      throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Cannot update another rider");
    }
    Actor rider =
        actorRepository
            .findById(riderId)
            .filter(a -> a.getRole() == Role.RIDER)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Rider not found"));

    locationStore.upsert(riderId, req.lat(), req.lng());
    rider.setOnline(true);
    actorRepository.save(rider);
    eventPublisher.publish(
        properties.getKafka().getTopics().getRiderEvents(),
        DomainEvent.of(
            "rider.location_updated",
            riderId,
            Map.of("lat", req.lat(), "lng", req.lng())));

    orderRepository
        .findByRiderIdAndStatusIn(
            riderId, List.of(OrderStatus.READY, OrderStatus.PICKED_UP, OrderStatus.ACCEPTED))
        .forEach(
            order -> {
              int eta =
                  etaCalculator.etaSeconds(
                      req.lat(), req.lng(), order.getDeliveryLat(), order.getDeliveryLng());
              order.setEtaSeconds(eta);
              orderRepository.save(order);
              orderService.publishTracking(order);
            });
  }

  @Transactional(readOnly = true)
  public OffersResponse listOffers(UserPrincipal user, String riderId) {
    if (user.getRole() != Role.ADMIN && !user.getId().equals(riderId)) {
      throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Cannot list another rider offers");
    }
    List<OfferView> offers =
        offerRepository.findByRiderIdAndStatus(riderId, OfferStatus.PENDING).stream()
            .filter(o -> o.getExpiresAt().isAfter(Instant.now()))
            .map(o -> new OfferView(o.getId(), o.getOrderId()))
            .toList();
    return new OffersResponse(offers);
  }

  @Transactional
  public OrderResponse acceptOffer(UserPrincipal user, String riderId, String offerId) {
    if (user.getRole() != Role.ADMIN && !user.getId().equals(riderId)) {
      throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Cannot accept for another rider");
    }

    DispatchOffer offer =
        offerRepository
            .findById(offerId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Offer not found"));

    if (!offer.getRiderId().equals(riderId)) {
      throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Offer belongs to another rider");
    }
    if (offer.getStatus() != OfferStatus.PENDING) {
      throw new ApiException(HttpStatus.CONFLICT, "OFFER_NOT_PENDING", "Offer is no longer pending");
    }
    if (!offer.getExpiresAt().isAfter(Instant.now())) {
      offer.expire();
      offerRepository.save(offer);
      throw new ApiException(HttpStatus.CONFLICT, "OFFER_EXPIRED", "Offer timed out");
    }

    FoodOrder order =
        orderRepository
            .findByIdForUpdate(offer.getOrderId())
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Order not found"));

    if (order.getStatus() != OrderStatus.READY || order.getRiderId() != null) {
      offer.supersede();
      offerRepository.save(offer);
      throw new ApiException(
          HttpStatus.CONFLICT, "ORDER_ALREADY_ASSIGNED", "Order already assigned or not READY");
    }

    Actor rider =
        actorRepository
            .findByIdForUpdate(riderId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Rider not found"));

    if (!rider.hasCapacity()) {
      throw new ApiException(HttpStatus.CONFLICT, "RIDER_AT_CAPACITY", "Rider is at capacity");
    }

    // Mark offline riders based on last ping age
    locationStore
        .get(riderId)
        .ifPresentOrElse(
            loc -> {
              long age =
                  Instant.now().getEpochSecond() - loc.updatedAt().getEpochSecond();
              if (age > properties.getDispatch().getOfflineAfterSeconds()) {
                rider.setOnline(false);
                actorRepository.save(rider);
                throw new ApiException(HttpStatus.CONFLICT, "RIDER_OFFLINE", "Rider is offline");
              }
            },
            () -> {
              throw new ApiException(HttpStatus.CONFLICT, "RIDER_OFFLINE", "Rider has no location");
            });

    order.assignRider(riderId);
    locationStore
        .get(riderId)
        .ifPresent(
            loc ->
                order.setEtaSeconds(
                    etaCalculator.etaSeconds(
                        loc.lat(), loc.lng(), order.getDeliveryLat(), order.getDeliveryLng())));
    orderRepository.save(order);

    rider.incrementActiveOrders();
    actorRepository.save(rider);

    offer.accept();
    offerRepository.save(offer);

    offerRepository.findByOrderId(order.getId()).stream()
        .filter(o -> o.getStatus() == OfferStatus.PENDING && !o.getId().equals(offerId))
        .forEach(
            o -> {
              o.supersede();
              offerRepository.save(o);
            });

    orderService.publishTracking(order);
    return OrderResponse.from(order);
  }
}
