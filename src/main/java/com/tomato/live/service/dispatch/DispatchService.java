package com.tomato.live.service.dispatch;

import com.tomato.live.config.TomatoProperties;
import com.tomato.live.domain.Actor;
import com.tomato.live.domain.DispatchOffer;
import com.tomato.live.domain.FoodOrder;
import com.tomato.live.domain.OfferStatus;
import com.tomato.live.domain.OrderStatus;
import com.tomato.live.domain.Role;
import com.tomato.live.repository.ActorRepository;
import com.tomato.live.repository.DispatchOfferRepository;
import com.tomato.live.repository.OrderRepository;
import com.tomato.live.service.location.LocationStore;
import com.tomato.live.service.location.RiderLocation;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DispatchService {

  private static final Logger log = LoggerFactory.getLogger(DispatchService.class);

  private final DispatchQueue dispatchQueue;
  private final OrderRepository orderRepository;
  private final ActorRepository actorRepository;
  private final DispatchOfferRepository offerRepository;
  private final LocationStore locationStore;
  private final TomatoProperties properties;

  public DispatchService(
      DispatchQueue dispatchQueue,
      OrderRepository orderRepository,
      ActorRepository actorRepository,
      DispatchOfferRepository offerRepository,
      LocationStore locationStore,
      TomatoProperties properties) {
    this.dispatchQueue = dispatchQueue;
    this.orderRepository = orderRepository;
    this.actorRepository = actorRepository;
    this.offerRepository = offerRepository;
    this.locationStore = locationStore;
    this.properties = properties;
  }

  public void enqueue(String orderId) {
    dispatchQueue.enqueue(orderId);
  }

  @Transactional
  public void processNext() {
    expireOffers();
    dispatchQueue.poll().ifPresent(this::tryOffer);
  }

  @Transactional
  public void expireOffers() {
    Instant now = Instant.now();
    List<DispatchOffer> expired =
        offerRepository.findByStatusAndExpiresAtBefore(OfferStatus.PENDING, now);
    for (DispatchOffer offer : expired) {
      offer.expire();
      offerRepository.save(offer);
      FoodOrder order = orderRepository.findById(offer.getOrderId()).orElse(null);
      if (order != null && order.getStatus() == OrderStatus.READY && order.getRiderId() == null) {
        dispatchQueue.enqueue(order.getId());
      }
    }
  }

  private void tryOffer(String orderId) {
    FoodOrder order = orderRepository.findByIdForUpdate(orderId).orElse(null);
    if (order == null) {
      return;
    }
    if (order.getStatus() != OrderStatus.READY || order.getRiderId() != null) {
      return;
    }
    if (offerRepository.findByOrderIdAndStatus(orderId, OfferStatus.PENDING).isPresent()) {
      return;
    }

    Set<String> alreadyTried = new HashSet<>();
    offerRepository.findByOrderId(orderId).forEach(o -> alreadyTried.add(o.getRiderId()));

    markSilentRidersOffline();

    List<RiderLocation> nearest =
        locationStore.findNearest(
            order.getRestaurantLat(),
            order.getRestaurantLng(),
            properties.getDispatch().getSearchRadiusKm(),
            50);

    for (RiderLocation loc : nearest) {
      if (alreadyTried.contains(loc.riderId())) {
        continue;
      }
      long age = Instant.now().getEpochSecond() - loc.updatedAt().getEpochSecond();
      if (age > properties.getDispatch().getOfflineAfterSeconds()) {
        continue;
      }
      Actor rider = actorRepository.findByIdForUpdate(loc.riderId()).orElse(null);
      if (rider == null || rider.getRole() != Role.RIDER || !rider.isOnline() || !rider.hasCapacity()) {
        continue;
      }

      Instant expires =
          Instant.now().plusSeconds(properties.getDispatch().getOfferTimeoutSeconds());
      DispatchOffer offer =
          new DispatchOffer(UUID.randomUUID().toString(), orderId, rider.getId(), expires);
      offerRepository.save(offer);
      log.info("Offered order {} to rider {} until {}", orderId, rider.getId(), expires);
      return;
    }
    // No eligible rider right now; recovery scan will re-enqueue.
    log.debug("No rider available for order {}", orderId);
  }

  @Transactional
  public void requeueUnassignedReadyOrders() {
    for (FoodOrder order : orderRepository.findByStatus(OrderStatus.READY)) {
      if (order.getRiderId() != null) {
        continue;
      }
      if (offerRepository.findByOrderIdAndStatus(order.getId(), OfferStatus.PENDING).isPresent()) {
        continue;
      }
      dispatchQueue.enqueue(order.getId());
    }
  }

  private void markSilentRidersOffline() {
    Instant cutoff =
        Instant.now().minusSeconds(properties.getDispatch().getOfflineAfterSeconds());
    for (Actor rider : actorRepository.findByRole(Role.RIDER)) {
      if (!rider.isOnline()) {
        continue;
      }
      locationStore
          .get(rider.getId())
          .ifPresentOrElse(
              loc -> {
                if (loc.updatedAt().isBefore(cutoff)) {
                  rider.setOnline(false);
                  actorRepository.save(rider);
                  locationStore.remove(rider.getId());
                }
              },
              () -> {
                rider.setOnline(false);
                actorRepository.save(rider);
              });
    }
  }
}
