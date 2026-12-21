package com.tomato.live.security;

import com.tomato.live.api.error.ApiException;
import com.tomato.live.domain.Role;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public final class SecurityUtils {

  private SecurityUtils() {}

  public static UserPrincipal currentUser() {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    if (auth == null || !(auth.getPrincipal() instanceof UserPrincipal principal)) {
      throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication required");
    }
    return principal;
  }

  public static void requireRole(Role... roles) {
    UserPrincipal user = currentUser();
    for (Role role : roles) {
      if (user.getRole() == role) {
        return;
      }
    }
    throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Insufficient role");
  }
}
