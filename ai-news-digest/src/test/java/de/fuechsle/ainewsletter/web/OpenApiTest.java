package de.fuechsle.ainewsletter.web;

import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.fuechsle.ainewsletter.support.ApiTestSupport;
import de.fuechsle.ainewsletter.support.TestTokens;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.ActiveProfiles;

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

  @Test
  void swaggerUiIsOnInTheDevProfile() throws Exception {
    mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
  }
}
