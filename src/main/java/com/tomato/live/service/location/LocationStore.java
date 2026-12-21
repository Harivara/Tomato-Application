package com.tomato.live.service.location;

import java.util.List;
import java.util.Optional;

public interface LocationStore {

  void upsert(String riderId, double lat, double lng);

  void remove(String riderId);

  Optional<RiderLocation> get(String riderId);

  List<RiderLocation> findNearest(double lat, double lng, double radiusKm, int limit);
}
