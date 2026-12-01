package de.fuechsle.ainewsletter.config;

import static org.assertj.core.api.Assertions.assertThat;

import de.fuechsle.ainewsletter.security.Roles;
import de.fuechsle.ainewsletter.support.PostgresTestSupport;
import java.util.Base64;
import org.cibseven.bpm.engine.AuthorizationService;
import org.cibseven.bpm.engine.authorization.Resources;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.mock.env.MockEnvironment;

/** Engine side of the engine UI (roadmap 25): admin rights and the key of the web client. */
@SpringBootTest
class EngineUiTest extends PostgresTestSupport {

  @Autowired private AuthorizationService authorizations;
  @Autowired private EngineAdminAuthorizations adminAuthorizations;
  @Autowired private Environment environment;

  @Test
  void adminGroupHasOneGrantPerResourceAlsoAfterAnotherStart() {
    adminAuthorizations.run(new DefaultApplicationArguments());

    for (Resources resource : Resources.values()) {
      assertThat(
              authorizations
                  .createAuthorizationQuery()
                  .groupIdIn(Roles.ADMIN)
                  .resourceType(resource)
                  .resourceId(EngineAdminAuthorizations.ANY)
                  .count())
          .as(resource.resourceName())
          .isEqualTo(1);
    }
    // Nothing for readers: the engine shows them no data
    assertThat(authorizations.createAuthorizationQuery().groupIdIn(Roles.VIEWER).count()).isZero();
  }

  @Test
  void webClientKeyIsGeneratedAtStartAndLongEnough() {
    String key = environment.getProperty(EngineUiSigningKey.PROPERTY);

    assertThat(key).hasSizeGreaterThanOrEqualTo(155);
    assertThat(Base64.getDecoder().decode(key)).hasSize(EngineUiSigningKey.KEY_BYTES);
  }

  @Test
  void keySetFromOutsideWins() {
    MockEnvironment outside = new MockEnvironment().withProperty(EngineUiSigningKey.PROPERTY, "x");
    new EngineUiSigningKey().postProcessEnvironment(outside, null);
    assertThat(outside.getProperty(EngineUiSigningKey.PROPERTY)).isEqualTo("x");

    MockEnvironment empty = new MockEnvironment();
    new EngineUiSigningKey().postProcessEnvironment(empty, null);
    assertThat(empty.getProperty(EngineUiSigningKey.PROPERTY))
        .isNotEqualTo(EngineUiSigningKey.newKey());
  }
}
