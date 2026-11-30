package de.fuechsle.ainewsletter.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

class KeycloakJwtTest {

  @Test
  void onlyKnownRealmRolesBecomeAuthorities() {
    AbstractAuthenticationToken authentication =
        KeycloakJwt.authentication()
            .convert(
                jwt(
                    Map.of(
                        "preferred_username",
                        "anna",
                        "realm_access",
                        Map.of(
                            "roles", List.of("VIEWER", "offline_access", "uma_authorization")))));

    assertThat(authentication.getName()).isEqualTo("anna");
    assertThat(authentication.getAuthorities())
        .extracting(GrantedAuthority::getAuthority)
        .containsExactly("ROLE_VIEWER");
  }

  @Test
  void tokenWithoutRolesOrUsernameHasNoRightsAndTheSubjectAsName() {
    AbstractAuthenticationToken authentication =
        KeycloakJwt.authentication().convert(jwt(Map.of("realm_access", Map.of("roles", "ADMIN"))));

    assertThat(authentication.getName()).isEqualTo("subject-1");
    assertThat(authentication.getAuthorities()).isEmpty();
  }

  private static Jwt jwt(Map<String, Object> claims) {
    return Jwt.withTokenValue("token")
        .header("alg", "RS256")
        .subject("subject-1")
        .issuedAt(Instant.now())
        .expiresAt(Instant.now().plusSeconds(60))
        .claims(all -> all.putAll(claims))
        .build();
  }
}
