package com.tomato.live.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.live.api.error.ErrorResponse;
import com.tomato.live.config.TomatoProperties;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

  @Bean
  SecurityFilterChain securityFilterChain(
      HttpSecurity http,
      JwtAuthenticationFilter jwtFilter,
      TomatoProperties properties,
      ObjectMapper objectMapper)
      throws Exception {
    http.csrf(csrf -> csrf.disable())
        .cors(Customizer.withDefaults())
        .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(
            auth -> {
              auth.requestMatchers(
                      "/",
                      "/index.html",
                      "/css/**",
                      "/js/**",
                      "/favicon.ico",
                      "/docs",
                      "/docs/**",
                      "/v3/api-docs",
                      "/v3/api-docs/**",
                      "/swagger-ui/**",
                      "/swagger-ui.html",
                      "/actuator/health",
                      "/actuator/info",
                      "/api/auth/login",
                      "/api/payments/webhook")
                  .permitAll();
              if (properties.getEval().isEnabled()) {
                auth.requestMatchers("/api/eval/**").permitAll();
              }
              auth.anyRequest().authenticated();
            })
        .exceptionHandling(
            ex ->
                ex.authenticationEntryPoint(
                        (req, res, e) ->
                            writeError(res, objectMapper, 401, "UNAUTHORIZED", "Authentication required"))
                    .accessDeniedHandler(
                        (req, res, e) ->
                            writeError(res, objectMapper, 403, "FORBIDDEN", "Access denied")))
        .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);
    return http.build();
  }

  private static void writeError(
      HttpServletResponse res, ObjectMapper mapper, int status, String code, String message)
      throws java.io.IOException {
    res.setStatus(status);
    res.setContentType(MediaType.APPLICATION_JSON_VALUE);
    mapper.writeValue(res.getOutputStream(), ErrorResponse.of(status, code, message));
  }
}
