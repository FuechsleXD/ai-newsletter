package de.fuechsle.ainewsletter.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import de.fuechsle.ainewsletter.web.RequestIdFilter;
import jakarta.servlet.Filter;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;

/**
 * Base class for tests of the REST API: the whole app with a real PostgreSQL, requests through
 * MockMvc (with the request ID filter and the security filter chain, as ADMIN by default). Test
 * data is created with SQL and unique names, because all tests share one database.
 */
@SpringBootTest
@RecordApplicationEvents
@Import(TestTokens.Decoder.class)
public abstract class ApiTestSupport extends PostgresTestSupport {

  // Test prices only, not real provider prices
  private static final String MODEL_INSERT =
      "INSERT INTO ai_model (provider_id, model_name, display_name, supports_web_search,"
          + " supports_structured_output, input_price_per_mtok, output_price_per_mtok,"
          + " price_per_search_call) VALUES (?, ?, ?, ?, ?, 3, 15, 0.01) RETURNING id";

  @Autowired protected JdbcTemplate jdbc;
  @Autowired private WebApplicationContext context;
  @Autowired private RequestIdFilter requestIdFilter;

  protected final JsonMapper json = new JsonMapper();
  protected MockMvc mvc;

  @BeforeEach
  void setUpMockMvc() {
    mvc = mvc(TestTokens.admin());
  }

  /**
   * MockMvc with request ID filter and security filter chain, like the real app; every request
   * carries the token ({@code null}: none).
   */
  protected MockMvc mvc(String token) {
    Filter security = context.getBean("springSecurityFilterChain", Filter.class);
    DefaultMockMvcBuilder builder =
        MockMvcBuilders.webAppContextSetup(context).addFilters(requestIdFilter, security);
    if (token != null) {
      builder.defaultRequest(get("/").header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }
    return builder.build();
  }

  /** Unique suffix for names in one test. */
  protected static String unique() {
    return UUID.randomUUID().toString().substring(0, 8);
  }

  protected ResultActions getJson(String path) throws Exception {
    return mvc.perform(get(path).accept(MediaType.APPLICATION_JSON));
  }

  protected ResultActions postJson(String path, Map<String, ?> body) throws Exception {
    return mvc.perform(
        post(path).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
  }

  protected ResultActions putJson(String path, Map<String, ?> body) throws Exception {
    return mvc.perform(
        put(path).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
  }

  /** A provider of its own, so tests can switch it off without touching other tests. */
  protected long provider() {
    String code = "API_" + unique().toUpperCase(Locale.ROOT);
    return jdbc.queryForObject(
        "INSERT INTO ai_provider (code, display_name, secret_name) VALUES (?, ?, ?) RETURNING id",
        Long.class,
        code,
        code,
        "newsdigest/test/ai/" + code.toLowerCase(Locale.ROOT));
  }

  protected long model(long providerId, boolean webSearch, boolean structuredOutput) {
    String name = "api-model-" + unique();
    return jdbc.queryForObject(
        MODEL_INSERT, Long.class, providerId, name, name, webSearch, structuredOutput);
  }

  protected long scheduleId() {
    return jdbc.queryForObject("SELECT min(id) FROM schedule", Long.class);
  }

  protected long schedule() {
    return jdbc.queryForObject(
        "INSERT INTO schedule (name, cron_expression, timezone) VALUES (?, '0 0 7 * * MON', 'UTC')"
            + " RETURNING id",
        Long.class,
        "API schedule " + unique());
  }

  protected long recipient() {
    return jdbc.queryForObject(
        "INSERT INTO recipient (email) VALUES (?) RETURNING id",
        Long.class,
        "api-" + unique() + "@example.test");
  }

  /** An active topic with one research model, the aggregator and one recipient. */
  protected long activeTopic(long aggregatorModelId, long researchModelId) {
    return activeTopic(scheduleId(), aggregatorModelId, researchModelId);
  }

  /** An active topic on the given schedule. */
  protected long activeTopic(long scheduleId, long aggregatorModelId, long researchModelId) {
    long topicId =
        jdbc.queryForObject(
            "INSERT INTO topic (name, schedule_id, aggregator_model_id) VALUES (?, ?, ?)"
                + " RETURNING id",
            Long.class,
            "API topic " + unique(),
            scheduleId,
            aggregatorModelId);
    jdbc.update(
        "INSERT INTO topic_model (topic_id, model_id) VALUES (?, ?)", topicId, researchModelId);
    jdbc.update(
        "INSERT INTO topic_recipient (topic_id, recipient_id) VALUES (?, ?)", topicId, recipient());
    return topicId;
  }

  protected long version(String table, long id) {
    return jdbc.queryForObject("SELECT version FROM " + table + " WHERE id = ?", Long.class, id);
  }
}
