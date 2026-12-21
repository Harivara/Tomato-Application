package com.tomato.live.api.error;

import java.time.Instant;
import java.util.List;

public record ErrorResponse(
    Instant timestamp, int status, String code, String message, List<String> details) {

  public static ErrorResponse of(int status, String code, String message) {
    return new ErrorResponse(Instant.now(), status, code, message, List.of());
  }

  public static ErrorResponse of(int status, String code, String message, List<String> details) {
    return new ErrorResponse(Instant.now(), status, code, message, details);
  }
}
