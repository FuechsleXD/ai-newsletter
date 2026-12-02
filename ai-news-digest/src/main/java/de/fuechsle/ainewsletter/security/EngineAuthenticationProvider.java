package de.fuechsle.ainewsletter.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import org.cibseven.bpm.engine.ProcessEngine;
import org.cibseven.bpm.engine.rest.security.auth.AuthenticationProvider;
import org.cibseven.bpm.engine.rest.security.auth.AuthenticationResult;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * Identity of an engine REST request (roadmap 25, ADR-010): the user and the groups come from the
 * Keycloak token that Spring Security already checked (EngineSecurityConfig). The realm roles
 * become engine groups ({@code ADMIN}, {@code VIEWER}), so the engine's authorization checks see
 * the same roles as the API. Nothing is stored in the engine's identity tables.
 */
public class EngineAuthenticationProvider implements AuthenticationProvider {

  private static final String ROLE_PREFIX = "ROLE_";

  @Override
  public AuthenticationResult extractAuthenticatedUser(
      HttpServletRequest request, ProcessEngine engine) {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (!(authentication instanceof JwtAuthenticationToken token)
        || !token.isAuthenticated()
        || token.getName() == null
        || token.getName().isBlank()) {
      return AuthenticationResult.unsuccessful();
    }
    AuthenticationResult result = AuthenticationResult.successful(token.getName());
    result.setGroups(groups(token));
    return result;
  }

  static List<String> groups(Authentication authentication) {
    return authentication.getAuthorities().stream()
        .map(GrantedAuthority::getAuthority)
        .filter(authority -> authority.startsWith(ROLE_PREFIX))
        .map(authority -> authority.substring(ROLE_PREFIX.length()))
        .toList();
  }

  /** Spring Security answers missing or invalid tokens before the request gets here. */
  @Override
  public void augmentResponseByAuthenticationChallenge(
      HttpServletResponse response, ProcessEngine engine) {
    // nothing to add
  }
}
