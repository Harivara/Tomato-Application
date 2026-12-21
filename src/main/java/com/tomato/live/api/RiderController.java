package com.tomato.live.api;

import com.tomato.live.api.dto.Dtos.LocationUpdateRequest;
import com.tomato.live.api.dto.Dtos.OffersResponse;
import com.tomato.live.api.dto.Dtos.OrderResponse;
import com.tomato.live.security.SecurityUtils;
import com.tomato.live.service.rider.RiderService;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/riders")
public class RiderController {

  private final RiderService riderService;

  public RiderController(RiderService riderService) {
    this.riderService = riderService;
  }

  @PostMapping("/{id}/location")
  public Map<String, String> location(
      @PathVariable String id, @Valid @RequestBody LocationUpdateRequest request) {
    riderService.updateLocation(SecurityUtils.currentUser(), id, request);
    return Map.of("status", "ok");
  }

  @GetMapping("/{id}/offers")
  public OffersResponse offers(@PathVariable String id) {
    return riderService.listOffers(SecurityUtils.currentUser(), id);
  }

  @PostMapping("/{id}/offers/{offerId}/accept")
  public OrderResponse accept(@PathVariable String id, @PathVariable String offerId) {
    return riderService.acceptOffer(SecurityUtils.currentUser(), id, offerId);
  }
}
