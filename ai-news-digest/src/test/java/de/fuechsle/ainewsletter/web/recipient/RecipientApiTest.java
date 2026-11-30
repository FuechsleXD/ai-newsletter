package de.fuechsle.ainewsletter.web.recipient;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.fuechsle.ainewsletter.support.ApiTestSupport;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RecipientApiTest extends ApiTestSupport {

  private static final String PATH = "/api/v1/recipients";

  @Test
  void addressIsStoredInLowerCaseAndOnlyOnce() throws Exception {
    // Test addresses only (example.test), golden rule 9
    String address = "Leser-" + unique() + "@Example.TEST";

    String body =
        postJson(PATH, Map.of("email", address, "displayName", "Leser"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.email").value(address.toLowerCase()))
            .andExpect(jsonPath("$.active").value(true))
            .andReturn()
            .getResponse()
            .getContentAsString();
    long id = json.readTree(body).get("id").asLong();

    postJson(PATH, Map.of("email", address.toLowerCase()))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.detail").value("Diese Adresse ist schon eingetragen"));
    putJson(PATH + "/" + id, Map.of("email", address, "active", false, "version", 0))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.active").value(false));
  }

  @Test
  void invalidAddressIsAFieldError() throws Exception {
    postJson(PATH, Map.of("email", "kein-at-zeichen"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("email"));
  }

  @Test
  void recipientCanAlwaysBeSwitchedOff() throws Exception {
    long provider = provider();
    long topic = activeTopic(model(provider, false, true), model(provider, true, false));
    long recipient =
        jdbc.queryForObject(
            "SELECT recipient_id FROM topic_recipient WHERE topic_id = ?", Long.class, topic);

    mvc.perform(post(PATH + "/" + recipient + "/deactivate"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.active").value(false));
  }
}
