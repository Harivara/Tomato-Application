package com.tomato.live.service.location;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "tomato.redis.enabled", havingValue = "false", matchIfMissing = true)
public class InMemoryLocationStore implements LocationStore {

  private final Map<String, RiderLocation> locations = new ConcurrentHashMap<>();

  @Override
  public void upsert(String riderId, double lat, double lng) {
    locations.put(riderId, new RiderLocation(riderId, lat, lng, Instant.now()));
  }

  @Override
  public void remove(String riderId) {
    locations.remove(riderId);
  }

  @Override
  public Optional<RiderLocation> get(String riderId) {
    return Optional.ofNullable(locations.get(riderId));
  }

  @Override
  public List<RiderLocation> findNearest(double lat, double lng, double radiusKm, int limit) {
    return locations.values().stream()
        .filter(loc -> Haversine.distanceKm(lat, lng, loc.lat(), loc.lng()) <= radiusKm)
        .sorted(Comparator.comparingDouble(loc -> Haversine.distanceKm(lat, lng, loc.lat(), loc.lng())))
        .limit(limit)
        .toList();
  }
}
