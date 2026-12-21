package com.tomato.live.security;

import com.tomato.live.config.TomatoProperties;
import com.tomato.live.domain.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Service;

@Service
public class JwtService {

  private final TomatoProperties properties;
  private final SecretKey key;

  public JwtService(TomatoProperties properties) {
    this.properties = properties;
    this.key = Keys.hmacShaKeyFor(properties.getJwt().getSecret().getBytes(StandardCharsets.UTF_8));
  }

  public String issueToken(String actorId, Role role) {
    Instant now = Instant.now();
    Instant exp = now.plusSeconds(properties.getJwt().getTtlSeconds());
    return Jwts.builder()
        .subject(actorId)
        .claim("role", role.name())
        .issuedAt(Date.from(now))
        .expiration(Date.from(exp))
        .signWith(key)
        .compact();
  }

  public Claims parse(String token) {
    return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
  }
}
