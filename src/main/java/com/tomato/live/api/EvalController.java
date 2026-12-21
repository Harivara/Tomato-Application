package com.tomato.live.api;

import com.tomato.live.api.dto.Dtos.EvalActorsRequest;
import com.tomato.live.api.dto.Dtos.EvalActorsResponse;
import com.tomato.live.service.eval.EvalService;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/eval")
@ConditionalOnProperty(name = "tomato.eval.enabled", havingValue = "true", matchIfMissing = true)
public class EvalController {

  private final EvalService evalService;

  public EvalController(EvalService evalService) {
    this.evalService = evalService;
  }

  @PostMapping("/actors")
  public EvalActorsResponse actors(@Valid @RequestBody EvalActorsRequest request) {
    return evalService.createActors(request);
  }
}
