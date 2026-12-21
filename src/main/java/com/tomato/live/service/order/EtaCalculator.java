package com.tomato.live.service.order;

import com.tomato.live.config.TomatoProperties;
import com.tomato.live.service.location.Haversine;
import org.springframework.stereotype.Component;

@Component
public class EtaCalculator {

  private final TomatoProperties properties;

  public EtaCalculator(TomatoProperties properties) {
    this.properties = properties;
  }

  public int etaSeconds(double fromLat, double fromLng, double toLat, double toLng) {
    double km = Haversine.distanceKm(fromLat, fromLng, toLat, toLng);
    double hours = km / properties.getEta().getAverageSpeedKmh();
    return Math.max(60, (int) Math.round(hours * 3600));
  }
}
