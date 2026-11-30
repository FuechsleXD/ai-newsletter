package de.fuechsle.ainewsletter.web.provider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.fuechsle.ainewsletter.support.ApiTestSupport;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ProviderApiTest extends ApiTestSupport {

  private static final String PATH = "/api/v1/providers";

  @Test
  void responseNamesTheSecretButNeverContainsAKey() throws Exception {
    long id = provider();

    String body =
        getJson(PATH + "/" + id)
            .andExpect(status().isOk())
            .andExpect(
                jsonPath("$.secretName")
                    .value(org.hamcrest.Matchers.startsWith("newsdigest/test/ai/")))
            // No secret with this name exists in the test environment
            .andExpect(jsonPath("$.secretPresent").value(false))
            .andReturn()
            .getResponse()
            .getContentAsString();

    assertThat(json.readTree(body).propertyNames())
        .containsExactlyInAnyOrder(
            "id",
            "code",
            "displayName",
            "secretName",
            "secretPresent",
            "maxConcurrentCalls",
            "active",
            "version",
            "createdAt",
            "updatedAt");
    getJson(PATH).andExpect(status().isOk()).andExpect(jsonPath("$.content").isArray());
  }

  @Test
  void providerIsChangedWithItsVersion() throws Exception {
    long id = provider();

    putJson(PATH + "/" + id, request("Neuer Name", "newsdigest/test/ai/other", true, 0))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.displayName").value("Neuer Name"))
        .andExpect(jsonPath("$.maxConcurrentCalls").value(3));
    putJson(PATH + "/" + id, request("x", "kein gültiger name!", true, 1))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("secretName"));
  }

  @Test
  void providerThatAnActiveTopicNeedsCannotBeSwitchedOff() throws Exception {
    long id = provider();
    activeTopic(model(id, false, true), model(id, true, false));

    putJson(PATH + "/" + id, request("Aus", "newsdigest/test/ai/x", false, 0))
        .andExpect(status().isConflict());
    assertThat(
            jdbc.queryForObject("SELECT active FROM ai_provider WHERE id = ?", Boolean.class, id))
        .isTrue();
  }

  private static Map<String, Object> request(
      String displayName, String secretName, boolean active, long version) {
    Map<String, Object> request = new HashMap<>();
    request.put("displayName", displayName);
    request.put("secretName", secretName);
    request.put("maxConcurrentCalls", 3);
    request.put("active", active);
    request.put("version", version);
    return request;
  }
}
