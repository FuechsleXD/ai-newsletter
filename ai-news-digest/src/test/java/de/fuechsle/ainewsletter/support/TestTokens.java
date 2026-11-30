package de.fuechsle.ainewsletter.support;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import de.fuechsle.ainewsletter.config.NewsDigestProperties;
import de.fuechsle.ainewsletter.security.KeycloakJwt;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.UnaryOperator;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/**
 * Self-signed access tokens in the form of Keycloak (docs/10-tests.md): a key of the tests only,
 * the issuer and audience of the default configuration. {@link Decoder} replaces the decoder of the
 * app, which would fetch the keys from Keycloak; the checks of {@link KeycloakJwt} stay the same.
 */
public final class TestTokens {

  public static final String ISSUER = "http://localhost:8180/realms/newsdigest";
  public static final String AUDIENCE = "newsdigest-api";

  private static final RSAKey KEY = generate();
  private static final RSAKey OTHER_KEY = generate();

  private TestTokens() {}

  public static String admin() {
    return token(claims -> claims);
  }

  public static String viewer() {
    return token(claims -> claims.claim("realm_access", Map.of("roles", List.of("VIEWER"))));
  }

  /** An access token of user {@code admin} with role ADMIN, changed by the customizer. */
  public static String token(UnaryOperator<JWTClaimsSet.Builder> customizer) {
    return sign(customizer.apply(defaults()).build(), KEY);
  }

  /** Signed with a key the app does not know. */
  public static String foreignSignature() {
    return sign(defaults().build(), OTHER_KEY);
  }

  private static JWTClaimsSet.Builder defaults() {
    Instant now = Instant.now();
    return new JWTClaimsSet.Builder()
        .jwtID(UUID.randomUUID().toString())
        .issuer(ISSUER)
        .audience(List.of(AUDIENCE, "account"))
        .subject(UUID.randomUUID().toString())
        .issueTime(Date.from(now))
        .notBeforeTime(Date.from(now))
        .expirationTime(Date.from(now.plusSeconds(300)))
        .claim("typ", "Bearer")
        .claim("azp", "newsdigest-ui")
        .claim("preferred_username", "admin")
        .claim("realm_access", Map.of("roles", List.of("ADMIN", "offline_access")));
  }

  private static String sign(JWTClaimsSet claims, RSAKey key) {
    try {
      SignedJWT jwt =
          new SignedJWT(
              new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(), claims);
      jwt.sign(new RSASSASigner(key));
      return jwt.serialize();
    } catch (JOSEException e) {
      throw new IllegalStateException(e);
    }
  }

  private static RSAKey generate() {
    try {
      return new RSAKeyGenerator(2048).keyID(UUID.randomUUID().toString()).generate();
    } catch (JOSEException e) {
      throw new IllegalStateException(e);
    }
  }

  /** Decoder with the test key instead of the keys of Keycloak. */
  @TestConfiguration(proxyBeanMethods = false)
  public static class Decoder {

    @Bean
    @Primary
    JwtDecoder testJwtDecoder(NewsDigestProperties properties) {
      try {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(KEY.toRSAPublicKey()).build();
        decoder.setJwtValidator(KeycloakJwt.validator(properties.auth()));
        return decoder;
      } catch (JOSEException e) {
        throw new IllegalStateException(e);
      }
    }
  }
}
