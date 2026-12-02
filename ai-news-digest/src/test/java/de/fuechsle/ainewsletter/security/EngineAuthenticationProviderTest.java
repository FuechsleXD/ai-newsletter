package de.fuechsle.ainewsletter.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import org.cibseven.bpm.engine.rest.security.auth.AuthenticationResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class EngineAuthenticationProviderTest {

  private final EngineAuthenticationProvider provider = new EngineAuthenticationProvider();

  @AfterEach
  void clear() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void userAndRealmRolesOfTheCheckedTokenBecomeEngineUserAndGroups() {
    Jwt jwt =
        Jwt.withTokenValue("t")
            .header("alg", "RS256")
            .claim("preferred_username", "admin")
            .issuedAt(Instant.now())
            .expiresAt(Instant.now().plusSeconds(60))
            .build();
    SecurityContextHolder.getContext()
        .setAuthentication(
            new JwtAuthenticationToken(
                jwt,
                List.of(
                    new SimpleGrantedAuthority("ROLE_ADMIN"),
                    new SimpleGrantedAuthority("SCOPE_profile")),
                "admin"));

    AuthenticationResult result = provider.extractAuthenticatedUser(null, null);

    assertThat(result.isAuthenticated()).isTrue();
    assertThat(result.getAuthenticatedUser()).isEqualTo("admin");
    // Only roles become groups, scopes do not
    assertThat(result.getGroups()).containsExactly("ADMIN");
  }

  @Test
  void withoutACheckedTokenThereIsNoEngineUser() {
    assertThat(provider.extractAuthenticatedUser(null, null).isAuthenticated()).isFalse();

    SecurityContextHolder.getContext()
        .setAuthentication(new TestingAuthenticationToken("someone", "x", "ROLE_ADMIN"));
    assertThat(provider.extractAuthenticatedUser(null, null).isAuthenticated()).isFalse();
  }
}
