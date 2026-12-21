package com.tomato.live.security;

import com.tomato.live.domain.Role;
import com.tomato.live.repository.ActorRepository;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

  private final JwtService jwtService;
  private final ActorRepository actorRepository;

  public JwtAuthenticationFilter(JwtService jwtService, ActorRepository actorRepository) {
    this.jwtService = jwtService;
    this.actorRepository = actorRepository;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    String header = request.getHeader(HttpHeaders.AUTHORIZATION);
    if (header != null && header.startsWith("Bearer ")) {
      String token = header.substring(7);
      try {
        Claims claims = jwtService.parse(token);
        String actorId = claims.getSubject();
        Role role = Role.valueOf(claims.get("role", String.class));
        actorRepository
            .findById(actorId)
            .ifPresent(
                actor -> {
                  UserPrincipal principal =
                      new UserPrincipal(actor.getId(), role, actor.getPasswordHash());
                  UsernamePasswordAuthenticationToken auth =
                      new UsernamePasswordAuthenticationToken(
                          principal, null, principal.getAuthorities());
                  SecurityContextHolder.getContext().setAuthentication(auth);
                });
      } catch (Exception ignored) {
        SecurityContextHolder.clearContext();
      }
    }
    filterChain.doFilter(request, response);
  }
}
