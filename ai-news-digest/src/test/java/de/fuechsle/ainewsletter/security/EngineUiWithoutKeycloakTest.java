package de.fuechsle.ainewsletter.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.fuechsle.ainewsletter.support.PostgresTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

/**
 * The app starts while Keycloak is down (docs/06-security.md), also with the engine UI (roadmap
 * 25): only its sign-in is not ready. Port 9 (discard) refuses the connection.
 */
@SpringBootTest(properties = "newsdigest.bpm.realm-url=http://127.0.0.1:9/realms/newsdigest")
class EngineUiWithoutKeycloakTest extends PostgresTestSupport {

  @Autowired private ApplicationContext context;

  @Test
  void appStartsAndOnlyTheEngineUiSignInWaitsForKeycloak() {
    EngineUiUserProvider provider = context.getBean("baseUserProvider", EngineUiUserProvider.class);

    assertThat(provider.isReady()).isFalse();
    assertThatThrownBy(() -> provider.authenticateUser(null))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("Keycloak");
  }
}
