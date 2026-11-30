package de.fuechsle.ainewsletter.web.run;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.fuechsle.ainewsletter.support.ProcessTestSupport;
import de.fuechsle.ainewsletter.support.TestTokens;
import de.fuechsle.ainewsletter.web.RequestIdFilter;
import jakarta.servlet.Filter;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Runs, manual start and costs over the API, with real runs of the process (fake provider,
 * Gotenberg, Mailpit). Runs that only need a row are inserted with SQL.
 */
@Import(TestTokens.Decoder.class)
class RunApiTest extends ProcessTestSupport {

  private final JsonMapper json = new JsonMapper();

  @Autowired private WebApplicationContext context;
  @Autowired private RequestIdFilter requestIdFilter;

  private MockMvc mvc;

  @BeforeEach
  void setUpMockMvc() {
    Filter security = context.getBean("springSecurityFilterChain", Filter.class);
    mvc =
        MockMvcBuilders.webAppContextSetup(context)
            .addFilters(requestIdFilter, security)
            .defaultRequest(
                get("/").header(HttpHeaders.AUTHORIZATION, "Bearer " + TestTokens.admin()))
            .build();
  }

  @Test
  void manualRunCanBeFollowedThroughDetailPdfMailAndCosts() throws Exception {
    String suffix = unique();
    long model = model("ok-" + suffix);
    long topic = topic("Api " + suffix, model, model);

    JsonNode started = body(start(topic).andExpect(status().isAccepted()));
    long runId = started.get("runId").asLong();
    awaitEnd(started.get("processInstanceId").asString());

    mvc.perform(get("/api/v1/runs/" + runId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.run.status").value("COMPLETED"))
        .andExpect(jsonPath("$.run.topicName").value("Api " + suffix))
        .andExpect(jsonPath("$.run.pdfAvailable").value(true))
        .andExpect(jsonPath("$.results[0].status").value("SUCCEEDED"))
        .andExpect(jsonPath("$.results[0].webSearches").value(1))
        .andExpect(jsonPath("$.newsItems.length()").value(2))
        .andExpect(jsonPath("$.newsItems[0].status").value("VALID"))
        .andExpect(jsonPath("$.aggregation.modelId").value(model))
        .andExpect(jsonPath("$.deliveries[0].status").value("SENT"))
        // 0.0205 research + 0.0105 aggregation
        .andExpect(jsonPath("$.totalCostUsd").value(0.031))
        .andExpect(jsonPath("$.currency").value("USD"));

    byte[] pdf =
        mvc.perform(get("/api/v1/runs/" + runId + "/pdf"))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_PDF))
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    assertThat(new String(pdf, 0, 5)).isEqualTo("%PDF-");
    mvc.perform(get("/api/v1/runs/" + runId + "/mail-preview"))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
        .andExpect(header().string("Content-Security-Policy", RunController.MAIL_PREVIEW_POLICY))
        .andExpect(content().string(containsString("Fake-Digest")));

    mvc.perform(get("/api/v1/runs?topicId=" + topic))
        .andExpect(jsonPath("$.content[0].id").value(runId))
        .andExpect(jsonPath("$.page.totalElements").value(1));
    mvc.perform(get("/api/v1/runs?topicId=" + topic + "&status=FAILED"))
        .andExpect(jsonPath("$.page.totalElements").value(0));
    LocalDate today = LocalDate.now(ZoneId.of("Europe/Berlin"));
    mvc.perform(get("/api/v1/costs?from=" + today + "&to=" + today + "&groupBy=topic"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.groupBy").value("topic"))
        .andExpect(jsonPath("$.rows[*].key", hasItem("Api " + suffix)));
  }

  @Test
  void startIsRejectedForUnknownOrInactiveTopicsAndWhileARunIsActive() throws Exception {
    String suffix = unique();
    long model = model("ok-" + suffix);
    long topic = topic("Reject " + suffix, model, model);

    start(Long.MAX_VALUE).andExpect(status().isNotFound());
    insertRun(topic, model, "RUNNING");
    start(topic).andExpect(status().isConflict()).andExpect(jsonPath("$.traceId").isNotEmpty());
    jdbc.update("UPDATE topic SET active = false WHERE id = ?", topic);
    start(topic)
        .andExpect(status().isConflict())
        .andExpect(
            jsonPath("$.detail").value("Topic " + topic + " ist nicht aktiv; zuerst einschalten"));
  }

  @Test
  void startIsRejectedWhenTheBudgetIsReached() throws Exception {
    long model = model("ok-" + unique());
    long topic = topic("Budget " + unique(), model, model);
    jdbc.update("INSERT INTO budget (month_limit_usd, warn_percent, active) VALUES (0, 80, true)");
    try {
      start(topic)
          .andExpect(status().isUnprocessableContent())
          .andExpect(jsonPath("$.title").value("Budget erreicht"));
    } finally {
      jdbc.update("UPDATE budget SET active = false WHERE active");
    }
  }

  @Test
  void moreThanThreeRunsAnHourAreRateLimited() throws Exception {
    long model = model("ok-" + unique());
    long topic = topic("Limit " + unique(), model, model);
    for (int i = 0; i < 3; i++) {
      insertRun(topic, model, "COMPLETED");
    }

    start(topic)
        .andExpect(status().isTooManyRequests())
        .andExpect(header().exists("Retry-After"))
        .andExpect(jsonPath("$.detail").value(containsString("Höchstens 3 Läufe pro Stunde")));
  }

  @Test
  void runningRunIsCancelledOnce() throws Exception {
    long model = model("ok-" + unique());
    long topic = topic("Cancel " + unique(), model, model);
    long runId = insertRun(topic, model, "RUNNING");

    mvc.perform(post("/api/v1/runs/" + runId + "/cancel"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CANCELLED"))
        .andExpect(jsonPath("$.errorMessage").value(RunController.CANCEL_REASON));
    mvc.perform(post("/api/v1/runs/" + runId + "/cancel")).andExpect(status().isConflict());
    mvc.perform(post("/api/v1/runs/" + Long.MAX_VALUE + "/cancel"))
        .andExpect(status().isNotFound());
  }

  @Test
  void runWithoutDigestHasNoPdfAndNoMail() throws Exception {
    long model = model("ok-" + unique());
    long topic = topic("Empty " + unique(), model, model);
    long runId = insertRun(topic, model, "FAILED");

    mvc.perform(get("/api/v1/runs/" + runId + "/pdf"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.detail").value("Lauf " + runId + " hat kein PDF"));
    mvc.perform(get("/api/v1/runs/" + runId + "/mail-preview"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.detail").value("Lauf " + runId + " hat keinen Digest"));
    mvc.perform(get("/api/v1/runs/" + runId))
        .andExpect(jsonPath("$.aggregation").isEmpty())
        .andExpect(jsonPath("$.totalCostUsd").value(0));
  }

  @Test
  void invalidFiltersAreBadRequests() throws Exception {
    mvc.perform(get("/api/v1/costs?from=2026-11-30&to=2026-11-01"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("to"));
    mvc.perform(get("/api/v1/costs?from=2026-11-01&to=2026-11-30&groupBy=provider"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("groupBy"));
    mvc.perform(get("/api/v1/costs?to=2026-11-30")).andExpect(status().isBadRequest());
    mvc.perform(get("/api/v1/runs?from=2026-11-30&to=2026-11-01"))
        .andExpect(status().isBadRequest());
    mvc.perform(get("/api/v1/runs?status=UNKNOWN")).andExpect(status().isBadRequest());
  }

  private ResultActions start(long topicId) throws Exception {
    return mvc.perform(post("/api/v1/topics/" + topicId + "/runs"));
  }

  private JsonNode body(ResultActions result) throws Exception {
    return json.readTree(result.andReturn().getResponse().getContentAsString());
  }

  /** A run row without a process instance, started now. */
  private long insertRun(long topicId, long modelId, String status) {
    return jdbc.queryForObject(
        "INSERT INTO digest_run (topic_id, aggregator_model_id, prompt_version, period_from,"
            + " period_to, status, finished_at)"
            + " VALUES (?, ?, 'v7', current_date - 7, current_date, ?,"
            + " CASE WHEN ? = 'RUNNING' THEN NULL ELSE now() END) RETURNING id",
        Long.class,
        topicId,
        modelId,
        status,
        status);
  }
}
