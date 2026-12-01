package de.fuechsle.ainewsletter.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.fuechsle.ainewsletter.support.ApiTestSupport;
import de.fuechsle.ainewsletter.support.TestTokens;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * The OpenAPI description that the frontend client is generated from (docs/05-api.md); open only in
 * profile dev (outside it denied, SecurityTest).
 */
@ActiveProfiles("dev")
class OpenApiTest extends ApiTestSupport {

  @Test
  void descriptionCoversTheApiButNotTheDevEndpoints() throws Exception {
    mvc.perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paths", hasKey("/api/v1/topics/{id}/models")))
        .andExpect(jsonPath("$.paths", hasKey("/api/v1/schedules/preview")))
        .andExpect(jsonPath("$.paths", hasKey("/api/v1/budget")))
        .andExpect(jsonPath("$.paths", hasKey("/api/v1/runs/{id}/mail-preview")))
        .andExpect(jsonPath("$.paths", hasKey("/api/v1/topics/{topicId}/runs")))
        .andExpect(jsonPath("$.paths", hasKey("/api/v1/costs")))
        .andExpect(jsonPath("$.paths", not(hasKey("/dev/topics/{topicId}/runs"))))
        .andExpect(
            jsonPath(
                    "$.components.securitySchemes.keycloak.flows.authorizationCode.authorizationUrl")
                .value(TestTokens.ISSUER + "/protocol/openid-connect/auth"))
        .andExpect(jsonPath("$.security[0].keycloak").isArray());
  }

  /**
   * The frontend generates its API client from a copy of the description
   * (frontend/openapi/newsdigest-api.json, docs/07-frontend.md). After a change to the API: {@code
   * ./mvnw test -Dtest=OpenApiTest -Dopenapi.write=true}, then {@code npm run api:generate} in
   * frontend/. Compared are paths and schemas; servers and the login URLs depend on the
   * environment.
   */
  @Test
  void frontendCopyMatchesTheDescription() throws Exception {
    String body =
        mvc.perform(get("/v3/api-docs"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString(StandardCharsets.UTF_8);
    ObjectNode actual = (ObjectNode) json.readTree(body);
    actual.remove("servers");
    actual.remove("security");
    ((ObjectNode) actual.get("components")).remove("securitySchemes");

    Path copy = Path.of("frontend/openapi/newsdigest-api.json");
    if (Boolean.getBoolean("openapi.write")) {
      Files.writeString(
          copy, json.writerWithDefaultPrettyPrinter().writeValueAsString(actual) + '\n');
    }
    JsonNode expected = json.readTree(Files.readString(copy));
    assertThat(actual.get("paths"))
        .as("frontend copy of the API description outdated, see Javadoc of this test")
        .isEqualTo(expected.get("paths"));
    assertThat(actual.get("components").get("schemas"))
        .as("frontend copy of the API description outdated, see Javadoc of this test")
        .isEqualTo(expected.get("components").get("schemas"));
  }

  @Test
  void swaggerUiIsOnInTheDevProfile() throws Exception {
    mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
  }
}
