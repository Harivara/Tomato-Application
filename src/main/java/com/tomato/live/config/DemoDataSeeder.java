package com.tomato.live.config;

import com.tomato.live.domain.Actor;
import com.tomato.live.domain.Role;
import com.tomato.live.repository.ActorRepository;
import com.tomato.live.service.location.LocationStore;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class DemoDataSeeder implements ApplicationRunner {

  private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

  public static final String DEMO_PASSWORD = "tomato123";

  private final TomatoProperties properties;
  private final ActorRepository actorRepository;
  private final PasswordEncoder passwordEncoder;
  private final LocationStore locationStore;

  public DemoDataSeeder(
      TomatoProperties properties,
      ActorRepository actorRepository,
      PasswordEncoder passwordEncoder,
      LocationStore locationStore) {
    this.properties = properties;
    this.actorRepository = actorRepository;
    this.passwordEncoder = passwordEncoder;
    this.locationStore = locationStore;
  }

  @Override
  public void run(ApplicationArguments args) {
    if (!properties.getDemo().isSeed()) {
      return;
    }
    seed("admin", Role.ADMIN, null, null, null);
    seed("customer1", Role.CUSTOMER, null, null, null);
    Actor restaurant = seed("restaurant1", Role.RESTAURANT, null, 12.9716, 77.5946);
    Actor rider = seed("rider1", Role.RIDER, 2, 12.9720, 77.5950);
    if (rider != null) {
      rider.setOnline(true);
      actorRepository.save(rider);
      locationStore.upsert(rider.getId(), 12.9720, 77.5950);
    }
    log.info(
        "operation=seedDemo feature=tomato-ui-kafka-docs status=exit password={} restaurantId={}",
        DEMO_PASSWORD,
        restaurant != null ? restaurant.getId() : "n/a");
  }

  private Actor seed(String name, Role role, Integer capacity, Double lat, Double lng) {
    return actorRepository
        .findByDisplayName(name)
        .orElseGet(
            () -> {
              Actor actor =
                  new Actor(
                      UUID.randomUUID().toString(),
                      role,
                      name,
                      passwordEncoder.encode(DEMO_PASSWORD),
                      capacity);
              if (lat != null && lng != null && role == Role.RIDER) {
                actor.setOnline(true);
              }
              return actorRepository.save(actor);
            });
  }
}
