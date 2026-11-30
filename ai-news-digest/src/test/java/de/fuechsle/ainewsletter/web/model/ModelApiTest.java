package de.fuechsle.ainewsletter.web.model;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.fuechsle.ainewsletter.support.ApiTestSupport;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ModelApiTest extends ApiTestSupport {

  private static final String PATH = "/api/v1/models";

  @Test
  void modelWithPricesIsCreatedChangedAndFiltered() throws Exception {
    long provider = provider();
    Map<String, Object> model = model(provider, "m-" + unique());

    String body =
        postJson(PATH, model)
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.currency").value("USD"))
            .andExpect(jsonPath("$.inputPricePerMtok").value(3))
            .andExpect(jsonPath("$.providerCode").isNotEmpty())
            .andReturn()
            .getResponse()
            .getContentAsString();
    long id = json.readTree(body).get("id").asLong();

    model.put("displayName", "Neu");
    model.put("supportsTemperature", true);
    model.put("temperature", 0.3);
    model.put("version", 0);
    putJson(PATH + "/" + id, model)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.displayName").value("Neu"))
        .andExpect(jsonPath("$.temperature").value(0.3));

    getJson(PATH + "?providerId=" + provider + "&webSearch=true")
        .andExpect(jsonPath("$.content.length()").value(1))
        .andExpect(jsonPath("$.content[*].supportsWebSearch", everyItem(is(true))));
    getJson(PATH + "?providerId=" + provider + "&webSearch=false")
        .andExpect(jsonPath("$.content.length()").value(0));
  }

  @Test
  void rulesAcrossFieldsAreFieldErrors() throws Exception {
    long provider = provider();

    Map<String, Object> temperature = model(provider, "m-" + unique());
    temperature.put("temperature", 0.5);
    postJson(PATH, temperature)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("temperature"));

    Map<String, Object> noSearchPrice = model(provider, "m-" + unique());
    noSearchPrice.remove("pricePerSearchCall");
    postJson(PATH, noSearchPrice)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("pricePerSearchCall"));

    Map<String, Object> halfTier = model(provider, "m-" + unique());
    halfTier.put("longContextThresholdTokens", 200_000);
    postJson(PATH, halfTier)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("longContextThresholdTokens"));

    Map<String, Object> negative = model(provider, "m-" + unique());
    negative.put("inputPricePerMtok", -1);
    postJson(PATH, negative)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("inputPricePerMtok"));
  }

  @Test
  void modelNameIsFixedAndDuplicatesConflict() throws Exception {
    long provider = provider();
    String name = "m-" + unique();
    long id =
        json.readTree(
                postJson(PATH, model(provider, name))
                    .andReturn()
                    .getResponse()
                    .getContentAsString())
            .get("id")
            .asLong();

    postJson(PATH, model(provider, name)).andExpect(status().isConflict());
    Map<String, Object> renamed = model(provider, name + "-2");
    renamed.put("version", 0);
    putJson(PATH + "/" + id, renamed)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("modelName"));
  }

  @Test
  void modelThatAnActiveTopicNeedsCannotBeSwitchedOff() throws Exception {
    long provider = provider();
    long aggregator = model(provider, false, true);
    long research = model(provider, true, false);
    activeTopic(aggregator, research);

    mvc.perform(post(PATH + "/" + aggregator + "/deactivate"))
        .andExpect(status().isConflict())
        .andExpect(
            jsonPath("$.detail")
                .value(org.hamcrest.Matchers.containsString("wird von aktiven Topics benötigt")));
    mvc.perform(post(PATH + "/" + research + "/deactivate")).andExpect(status().isConflict());

    // A second research model makes the first one dispensable
    long second = model(provider, true, false);
    jdbc.update(
        "INSERT INTO topic_model (topic_id, model_id)"
            + " SELECT topic_id, ? FROM topic_model WHERE model_id = ?",
        second,
        research);
    mvc.perform(post(PATH + "/" + research + "/deactivate"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.active").value(false));
  }

  private static Map<String, Object> model(long provider, String name) {
    Map<String, Object> model = new HashMap<>();
    model.put("providerId", provider);
    model.put("modelName", name);
    model.put("displayName", name);
    model.put("supportsWebSearch", true);
    model.put("supportsStructuredOutput", true);
    model.put("supportsTemperature", false);
    // Test prices only, not real provider prices
    model.put("inputPricePerMtok", 3);
    model.put("outputPricePerMtok", 15);
    model.put("pricePerSearchCall", 0.01);
    return model;
  }
}
