package de.fuechsle.ainewsletter.web.topic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.fuechsle.ainewsletter.service.ScheduleConfigChangedEvent;
import de.fuechsle.ainewsletter.support.ApiTestSupport;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.event.ApplicationEvents;

class TopicApiTest extends ApiTestSupport {

  private static final String PATH = "/api/v1/topics";

  @Autowired private ApplicationEvents events;

  @Test
  void newTopicStartsInactiveAndIsSwitchedOnOnceModelsAndRecipientsAreSet() throws Exception {
    long provider = provider();
    long aggregator = model(provider, false, true);
    long research = model(provider, true, false);
    long recipient = recipient();
    String name = "Topic " + unique();

    String body =
        postJson(PATH, topic(name, aggregator, null, null))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.active").value(false))
            .andExpect(jsonPath("$.aggregatorModelId").value(aggregator))
            .andExpect(jsonPath("$.scheduleName").isNotEmpty())
            .andReturn()
            .getResponse()
            .getContentAsString();
    long id = json.readTree(body).get("id").asLong();

    // Active without models is rejected
    putJson(PATH + "/" + id, topic(name, aggregator, true, version("topic", id)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("active"))
        .andExpect(
            jsonPath("$.detail")
                .value("Ein aktives Topic braucht mindestens ein Recherche-Modell"));

    // Assigning models or recipients changes the version of the topic as well
    putJson(PATH + "/" + id + "/models", Map.of("modelIds", List.of(research)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.modelIds", contains((int) research)));
    putJson(PATH + "/" + id, topic(name, aggregator, true, version("topic", id)))
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.detail")
                .value("Ein aktives Topic braucht mindestens einen aktiven Empfänger"));
    putJson(PATH + "/" + id + "/recipients", Map.of("recipientIds", List.of(recipient)))
        .andExpect(status().isOk());

    putJson(PATH + "/" + id, topic(name, aggregator, true, version("topic", id)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.active").value(true));
    getJson(PATH + "/" + id + "/recipients")
        .andExpect(jsonPath("$.recipientIds", contains((int) recipient)));
    mvc.perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                PATH + "/" + id + "/deactivate"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.active").value(false));
    // Every change of the topic reloads the scheduler
    assertThat(events.stream(ScheduleConfigChangedEvent.class)).hasSizeGreaterThanOrEqualTo(4);
  }

  @Test
  void unsuitableModelsAreRejected() throws Exception {
    long provider = provider();
    long withoutStructuredOutput = model(provider, true, false);
    long aggregator = model(provider, false, true);

    postJson(PATH, topic("Topic " + unique(), withoutStructuredOutput, null, null))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("aggregatorModelId"));
    long id =
        json.readTree(
                postJson(PATH, topic("Topic " + unique(), aggregator, null, null))
                    .andReturn()
                    .getResponse()
                    .getContentAsString())
            .get("id")
            .asLong();
    putJson(PATH + "/" + id + "/models", Map.of("modelIds", List.of(aggregator)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("modelIds"));
    putJson(PATH + "/" + id + "/models", Map.of("modelIds", List.of(Long.MAX_VALUE)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.detail").value("Modell " + Long.MAX_VALUE + " existiert nicht"));
  }

  @Test
  void duplicateNameIsAConflictAndUnknownTopicNotFound() throws Exception {
    long provider = provider();
    long aggregator = model(provider, false, true);
    String name = "Topic " + unique();
    postJson(PATH, topic(name, aggregator, null, null)).andExpect(status().isCreated());

    postJson(PATH, topic(name, aggregator, null, null)).andExpect(status().isConflict());
    getJson(PATH + "/" + Long.MAX_VALUE).andExpect(status().isNotFound());
    getJson(PATH + "?size=1").andExpect(jsonPath("$.content.length()").value(1));
  }

  private Map<String, Object> topic(String name, long aggregator, Boolean active, Long version) {
    Map<String, Object> topic = new HashMap<>();
    topic.put("name", name);
    topic.put("description", "Beschreibung");
    topic.put("scheduleId", scheduleId());
    topic.put("aggregatorModelId", aggregator);
    topic.put("active", active);
    topic.put("version", version);
    return topic;
  }
}
