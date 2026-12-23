package com.tomato.live.api;

import com.tomato.live.api.dto.Dtos.RestaurantView;
import com.tomato.live.domain.Role;
import com.tomato.live.repository.ActorRepository;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/restaurants")
public class RestaurantController {

  private final ActorRepository actorRepository;

  public RestaurantController(ActorRepository actorRepository) {
    this.actorRepository = actorRepository;
  }

  @GetMapping
  public List<RestaurantView> list() {
    return actorRepository.findByRole(Role.RESTAURANT).stream()
        .map(a -> new RestaurantView(a.getId(), a.getDisplayName()))
        .toList();
  }
}
