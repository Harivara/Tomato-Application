package com.tomato.live.service.eval;

import com.tomato.live.api.dto.Dtos.ActorToken;
import com.tomato.live.api.dto.Dtos.EvalActorsRequest;
import com.tomato.live.api.dto.Dtos.EvalActorsResponse;
import com.tomato.live.api.dto.Dtos.RiderToken;
import com.tomato.live.api.error.ApiException;
import com.tomato.live.config.TomatoProperties;
import com.tomato.live.domain.Actor;
import com.tomato.live.domain.Role;
import com.tomato.live.repository.ActorRepository;
import com.tomato.live.security.JwtService;
import com.tomato.live.service.location.LocationStore;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EvalService {

  private final TomatoProperties properties;
  private final ActorRepository actorRepository;
  private final PasswordEncoder passwordEncoder;
  private final JwtService jwtService;
  private final LocationStore locationStore;

  public EvalService(
      TomatoProperties properties,
      ActorRepository actorRepository,
      PasswordEncoder passwordEncoder,
      JwtService jwtService,
      LocationStore locationStore) {
    this.properties = properties;
    this.actorRepository = actorRepository;
    this.passwordEncoder = passwordEncoder;
    this.jwtService = jwtService;
    this.locationStore = locationStore;
  }

  @Transactional
  public EvalActorsResponse createActors(EvalActorsRequest req) {
    if (!properties.getEval().isEnabled()) {
      throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Eval endpoints disabled");
    }

    int capacity = req.rider_capacity() == null ? 2 : req.rider_capacity();
    double lat = req.near().lat();
    double lng = req.near().lng();

    List<RiderToken> riders = new ArrayList<>();
    List<ActorToken> restaurants = new ArrayList<>();
    List<ActorToken> customers = new ArrayList<>();

    for (int i = 0; i < req.riders(); i++) {
      Actor rider = createActor(Role.RIDER, "rider-" + i, capacity);
      double jitterLat = lat + ((i % 10) * 0.001);
      double jitterLng = lng + ((i / 10) * 0.001);
      locationStore.upsert(rider.getId(), jitterLat, jitterLng);
      rider.setOnline(true);
      actorRepository.save(rider);
      riders.add(new RiderToken(rider.getId(), jwtService.issueToken(rider.getId(), Role.RIDER), capacity));
    }
    for (int i = 0; i < req.restaurants(); i++) {
      Actor restaurant = createActor(Role.RESTAURANT, "restaurant-" + i, null);
      restaurants.add(
          new ActorToken(restaurant.getId(), jwtService.issueToken(restaurant.getId(), Role.RESTAURANT)));
    }
    for (int i = 0; i < req.customers(); i++) {
      Actor customer = createActor(Role.CUSTOMER, "customer-" + i, null);
      customers.add(
          new ActorToken(customer.getId(), jwtService.issueToken(customer.getId(), Role.CUSTOMER)));
    }

    return new EvalActorsResponse(riders, restaurants, customers);
  }

  private Actor createActor(Role role, String name, Integer capacity) {
    Actor actor =
        new Actor(
            UUID.randomUUID().toString(),
            role,
            name,
            passwordEncoder.encode("eval-" + UUID.randomUUID()),
            capacity);
    return actorRepository.save(actor);
  }
}
