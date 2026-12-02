package de.fuechsle.ainewsletter.config;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/**
 * Key of the CIB seven web client for its own session tokens (roadmap 25): generated at every start
 * and held in memory only, so it is no secret to store anywhere. After a restart the web client
 * signs the user in again through the Keycloak session, without a password. A key set from outside
 * (property {@value #PROPERTY}) wins.
 */
public class EngineUiSigningKey implements EnvironmentPostProcessor {

  static final String PROPERTY = "cibseven.webclient.authentication.jwtSecret";

  /** The web client wants at least 155 Base64 characters; 192 bytes give 256. */
  static final int KEY_BYTES = 192;

  private static final SecureRandom RANDOM = new SecureRandom();

  @Override
  public void postProcessEnvironment(
      ConfigurableEnvironment environment, SpringApplication application) {
    if (environment.containsProperty(PROPERTY)) {
      return;
    }
    environment
        .getPropertySources()
        .addLast(new MapPropertySource("engineUiSigningKey", Map.of(PROPERTY, newKey())));
  }

  static String newKey() {
    byte[] key = new byte[KEY_BYTES];
    RANDOM.nextBytes(key);
    return Base64.getEncoder().encodeToString(key);
  }
}
