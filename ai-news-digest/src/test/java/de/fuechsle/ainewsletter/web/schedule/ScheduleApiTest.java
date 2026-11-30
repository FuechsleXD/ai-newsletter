package de.fuechsle.ainewsletter.web.schedule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.fuechsle.ainewsletter.service.ScheduleConfigChangedEvent;
import de.fuechsle.ainewsletter.support.ApiTestSupport;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.event.ApplicationEvents;
import tools.jackson.databind.JsonNode;

class ScheduleApiTest extends ApiTestSupport {

  private static final String PATH = "/api/v1/schedules";

  @Autowired private ApplicationEvents events;

  @Test
  void createdScheduleCanBeReadAndChanged() throws Exception {
    String name = "Täglich " + unique();
    String body =
        postJson(PATH, Map.of("name", name, "cronExpression", "0 0 6 * * *", "timezone", "UTC"))
            .andExpect(status().isCreated())
            .andExpect(header().string("Location", matchesPattern(PATH + "/\\d+")))
            .andExpect(jsonPath("$.name").value(name))
            .andExpect(jsonPath("$.version").value(0))
            .andReturn()
            .getResponse()
            .getContentAsString();
    long id = json.readTree(body).get("id").asLong();

    putJson(
            PATH + "/" + id,
            Map.of(
                "name",
                name,
                "cronExpression",
                "0 30 6 * * MON-FRI",
                "timezone",
                "Europe/Berlin",
                "version",
                0))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.cronExpression").value("0 30 6 * * MON-FRI"))
        .andExpect(jsonPath("$.version").value(1));
    getJson(PATH + "/" + id).andExpect(jsonPath("$.timezone").value("Europe/Berlin"));
    // The scheduler reloads after the change
    assertThat(events.stream(ScheduleConfigChangedEvent.class)).hasSize(1);
  }

  @Test
  void invalidValuesAreFieldErrors() throws Exception {
    postJson(PATH, Map.of("name", "", "cronExpression", "0 0 6 * * *", "timezone", "UTC"))
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value("Ungültige Anfrage"))
        .andExpect(jsonPath("$.errors[0].field").value("name"))
        .andExpect(jsonPath("$.instance").value(PATH))
        .andExpect(jsonPath("$.traceId").isNotEmpty());
    postJson(
            PATH,
            Map.of("name", "x" + unique(), "cronExpression", "jeden Montag", "timezone", "UTC"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("cronExpression"));
    postJson(
            PATH,
            Map.of(
                "name", "x" + unique(), "cronExpression", "0 0 6 * * *", "timezone", "Mars/Base"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("timezone"));
  }

  @Test
  void unreadableJsonIsABadRequestWithoutParserDetails() throws Exception {
    mvc.perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(PATH)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": "))
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.detail").value("Der Inhalt der Anfrage ist kein gültiges JSON dieser Form"))
        .andExpect(jsonPath("$.traceId").isNotEmpty());
  }

  @Test
  void duplicateNameAndOutdatedVersionAreConflicts() throws Exception {
    String name = "Doppelt " + unique();
    Map<String, Object> schedule =
        Map.of("name", name, "cronExpression", "0 0 6 * * *", "timezone", "UTC");
    long id = id(postJson(PATH, schedule).andReturn().getResponse().getContentAsString());

    postJson(PATH, schedule)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.detail").value("Der Name \"" + name + "\" ist schon vergeben"));
    putJson(
            PATH + "/" + id,
            Map.of("name", name, "cronExpression", "0 0 7 * * *", "timezone", "UTC", "version", 5))
        .andExpect(status().isConflict())
        .andExpect(
            jsonPath("$.detail")
                .value("Zeitplan " + id + " wurde inzwischen geändert; bitte neu laden"));
    putJson(PATH + "/" + id, schedule)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("version"));
  }

  @Test
  void scheduleInUseCannotBeDeletedAnUnusedOneCan() throws Exception {
    long used = schedule();
    long provider = provider();
    activeTopic(used, model(provider, false, true), model(provider, true, false));
    mvc.perform(delete(PATH + "/" + used))
        .andExpect(status().isConflict())
        .andExpect(
            jsonPath("$.detail")
                .value(org.hamcrest.Matchers.endsWith("wird noch von einem Topic verwendet")));

    long unused =
        id(
            postJson(
                    PATH,
                    Map.of(
                        "name",
                        "Weg " + unique(),
                        "cronExpression",
                        "0 0 6 * * *",
                        "timezone",
                        "UTC"))
                .andReturn()
                .getResponse()
                .getContentAsString());
    mvc.perform(delete(PATH + "/" + unused)).andExpect(status().isNoContent());
    getJson(PATH + "/" + unused)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.detail").value("Zeitplan " + unused + " existiert nicht"))
        .andExpect(header().exists("X-Request-Id"));
  }

  @Test
  void previewShowsTheNextFiveRunsInUtc() throws Exception {
    getJson(PATH + "/preview?cron=0 0 7 * * MON&timezone=Europe/Berlin")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.nextRuns", hasSize(5)))
        // 07:00 in Berlin is 05:00 or 06:00 UTC, depending on daylight saving time
        .andExpect(jsonPath("$.nextRuns[0]").value(matchesPattern(".*T0[56]:00:00Z")));
    getJson(PATH + "/preview?cron=0 0 7 * *&timezone=UTC")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("cronExpression"));
  }

  @Test
  void listsArePagedWithALimitAndCheckedSort() throws Exception {
    getJson(PATH + "?size=500")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.page.size").value(100))
        .andExpect(jsonPath("$.content").isArray());
    getJson(PATH)
        .andExpect(jsonPath("$.page.size").value(20))
        .andExpect(jsonPath("$.page.totalElements").isNumber());
    getJson(PATH + "?sort=password,asc")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("sort"));
  }

  private long id(String body) {
    JsonNode node = json.readTree(body);
    return node.get("id").asLong();
  }
}
