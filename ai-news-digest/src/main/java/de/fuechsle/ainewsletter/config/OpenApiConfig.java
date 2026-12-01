package de.fuechsle.ainewsletter.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.OAuthFlow;
import io.swagger.v3.oas.models.security.OAuthFlows;
import io.swagger.v3.oas.models.security.Scopes;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * OpenAPI description of {@code /api/v1} (docs/05-api.md): every endpoint needs a token of the
 * Keycloak realm. In profile {@code dev} Swagger UI logs in with the client {@code newsdigest-ui}
 * (authorization code with PKCE, application-dev.yml).
 */
// Own bean name: the CIB seven webclient (roadmap 25) brings a configuration "openApiConfig" too
@Configuration(value = "newsDigestOpenApiConfig", proxyBeanMethods = false)
public class OpenApiConfig {

  static final String KEYCLOAK = "keycloak";

  // Primary: the web client of the engine UI defines an OpenAPI bean for its own services
  @Bean
  @Primary
  OpenAPI openApi(NewsDigestProperties properties) {
    String realm = properties.auth().issuer() + "/protocol/openid-connect";
    SecurityScheme keycloak =
        new SecurityScheme()
            .type(SecurityScheme.Type.OAUTH2)
            .description("Access Token des Keycloak-Realms newsdigest (Rollen ADMIN, VIEWER)")
            .flows(
                new OAuthFlows()
                    .authorizationCode(
                        new OAuthFlow()
                            .authorizationUrl(realm + "/auth")
                            .tokenUrl(realm + "/token")
                            .scopes(new Scopes().addString("openid", "Anmeldung"))));
    return new OpenAPI()
        .info(new Info().title("AI News Digest API").version("v1"))
        .components(new Components().addSecuritySchemes(KEYCLOAK, keycloak))
        .addSecurityItem(new SecurityRequirement().addList(KEYCLOAK));
  }
}
