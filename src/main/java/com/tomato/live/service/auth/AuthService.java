package com.tomato.live.service.auth;

import com.tomato.live.api.dto.Dtos.LoginRequest;
import com.tomato.live.api.dto.Dtos.LoginResponse;
import com.tomato.live.api.dto.Dtos.MeResponse;
import com.tomato.live.api.error.ApiException;
import com.tomato.live.domain.Actor;
import com.tomato.live.repository.ActorRepository;
import com.tomato.live.security.JwtService;
import com.tomato.live.security.UserPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

  private final ActorRepository actorRepository;
  private final PasswordEncoder passwordEncoder;
  private final JwtService jwtService;

  public AuthService(
      ActorRepository actorRepository, PasswordEncoder passwordEncoder, JwtService jwtService) {
    this.actorRepository = actorRepository;
    this.passwordEncoder = passwordEncoder;
    this.jwtService = jwtService;
  }

  @Transactional(readOnly = true)
  public LoginResponse login(LoginRequest request) {
    Actor actor =
        actorRepository
            .findByDisplayName(request.username())
            .or(() -> actorRepository.findById(request.username()))
            .orElseThrow(
                () -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Invalid credentials"));

    if (!passwordEncoder.matches(request.password(), actor.getPasswordHash())) {
      throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Invalid credentials");
    }

    String token = jwtService.issueToken(actor.getId(), actor.getRole());
    return new LoginResponse(
        token, actor.getId(), actor.getDisplayName(), actor.getRole().name(), actor.getCapacity());
  }

  @Transactional(readOnly = true)
  public MeResponse me(UserPrincipal user) {
    Actor actor =
        actorRepository
            .findById(user.getId())
            .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Unknown user"));
    return new MeResponse(
        actor.getId(), actor.getDisplayName(), actor.getRole().name(), actor.getCapacity(), actor.isOnline());
  }
}
