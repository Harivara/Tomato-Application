package com.tomato.live.api;

import com.tomato.live.api.dto.Dtos.SupportAskRequest;
import com.tomato.live.api.dto.Dtos.SupportAskResponse;
import com.tomato.live.security.SecurityUtils;
import com.tomato.live.service.support.SupportService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/support")
public class SupportController {

  private final SupportService supportService;

  public SupportController(SupportService supportService) {
    this.supportService = supportService;
  }

  @PostMapping("/ask")
  public SupportAskResponse ask(@Valid @RequestBody SupportAskRequest request) {
    return supportService.ask(SecurityUtils.currentUser(), request);
  }
}
