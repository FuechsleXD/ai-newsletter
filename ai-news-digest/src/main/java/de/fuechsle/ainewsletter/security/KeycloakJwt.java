package de.fuechsle.ainewsletter.security;

import de.fuechsle.ainewsletter.config.NewsDigestProperties;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * What the app accepts from a Keycloak token (docs/06-security.md, "JWT-Prüfung im Backend").
 *
 * <ul>
 *   <li>Issuer of the realm, audience {@code newsdigest-api}, {@code exp} and {@code nbf} with the
 *       configured tolerance
 *   <li>Only access tokens: Keycloak marks them with {@code typ = Bearer}; ID tokens have {@code
 *       typ = ID} (and usually the client as audience)
 *   <li>Roles from {@code realm_access.roles}, only {@code ADMIN} and {@code VIEWER}
 * </ul>
 */
public final class KeycloakJwt {

  static final String ACCESS_TOKEN_TYPE = "Bearer";
  static final String USERNAME_CLAIM = "preferred_username";

  private KeycloakJwt() {}

  /** All checks of a token besides the signature. */
  public static OAuth2TokenValidator<Jwt> validator(NewsDigestProperties.Auth auth) {
    return new DelegatingOAuth2TokenValidator<>(
        new JwtTimestampValidator(auth.clockSkew()),
        new JwtIssuerValidator(auth.issuer()),
        new JwtClaimValidator<List<String>>(
            JwtClaimNames.AUD,
            audiences -> audiences != null && audiences.contains(auth.audience())),
        new JwtClaimValidator<String>("typ", ACCESS_TOKEN_TYPE::equals));
  }

  /** The authentication of a checked token: name and the known realm roles. */
  public static Converter<Jwt, AbstractAuthenticationToken> authentication() {
    return jwt -> {
      String name = jwt.getClaimAsString(USERNAME_CLAIM);
      return new JwtAuthenticationToken(jwt, roles(jwt), name != null ? name : jwt.getSubject());
    };
  }

  static Collection<GrantedAuthority> roles(Jwt jwt) {
    Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
    if (realmAccess == null || !(realmAccess.get("roles") instanceof Collection<?> roles)) {
      return List.of();
    }
    return roles.stream()
        .filter(String.class::isInstance)
        .map(String.class::cast)
        .filter(Roles.KNOWN::contains)
        .<GrantedAuthority>map(role -> new SimpleGrantedAuthority("ROLE_" + role))
        .toList();
  }
}
