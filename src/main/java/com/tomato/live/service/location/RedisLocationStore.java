package com.tomato.live.service.location;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.geo.Circle;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.GeoResult;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.geo.Metrics;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "tomato.redis.enabled", havingValue = "true")
public class RedisLocationStore implements LocationStore {

  static final String GEO_KEY = "riders:geo";
  static final String META_KEY_PREFIX = "riders:loc:";

  private final StringRedisTemplate redis;

  public RedisLocationStore(StringRedisTemplate redis) {
    this.redis = redis;
  }

  @Override
  public void upsert(String riderId, double lat, double lng) {
    redis.opsForGeo().add(GEO_KEY, new Point(lng, lat), riderId);
    Instant now = Instant.now();
    redis
        .opsForHash()
        .putAll(
            META_KEY_PREFIX + riderId,
            java.util.Map.of(
                "lat",
                Double.toString(lat),
                "lng",
                Double.toString(lng),
                "updatedAt",
                now.toString()));
  }

  @Override
  public void remove(String riderId) {
    redis.opsForGeo().remove(GEO_KEY, riderId);
    redis.delete(META_KEY_PREFIX + riderId);
  }

  @Override
  public Optional<RiderLocation> get(String riderId) {
    Object lat = redis.opsForHash().get(META_KEY_PREFIX + riderId, "lat");
    Object lng = redis.opsForHash().get(META_KEY_PREFIX + riderId, "lng");
    Object updatedAt = redis.opsForHash().get(META_KEY_PREFIX + riderId, "updatedAt");
    if (lat == null || lng == null || updatedAt == null) {
      return Optional.empty();
    }
    return Optional.of(
        new RiderLocation(
            riderId,
            Double.parseDouble(lat.toString()),
            Double.parseDouble(lng.toString()),
            Instant.parse(updatedAt.toString())));
  }

  @Override
  public List<RiderLocation> findNearest(double lat, double lng, double radiusKm, int limit) {
    Circle circle = new Circle(new Point(lng, lat), new Distance(radiusKm, Metrics.KILOMETERS));
    RedisGeoCommands.GeoRadiusCommandArgs args =
        RedisGeoCommands.GeoRadiusCommandArgs.newGeoRadiusArgs()
            .includeDistance()
            .sortAscending()
            .limit(limit);
    GeoResults<RedisGeoCommands.GeoLocation<String>> results =
        redis.opsForGeo().radius(GEO_KEY, circle, args);
    if (results == null) {
      return List.of();
    }
    List<RiderLocation> out = new ArrayList<>();
    for (GeoResult<RedisGeoCommands.GeoLocation<String>> result : results) {
      String riderId = result.getContent().getName();
      get(riderId).ifPresent(out::add);
    }
    return out;
  }
}
