package de.fuechsle.ainewsletter.web.budget;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.fuechsle.ainewsletter.support.ApiTestSupport;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** The budget is global; every test switches its rows off again, like BudgetProcessTest. */
class BudgetApiTest extends ApiTestSupport {

  private static final String PATH = "/api/v1/budget";

  @AfterEach
  void switchOffBudgetRows() {
    jdbc.update("UPDATE budget SET active = false WHERE active");
  }

  @Test
  void withoutABudgetRowTheDefaultsApply() throws Exception {
    getJson(PATH)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.source").value("default"))
        .andExpect(jsonPath("$.monthlyLimitUsd").value(10))
        .andExpect(jsonPath("$.warnPercent").value(80))
        .andExpect(jsonPath("$.currency").value("USD"))
        .andExpect(
            jsonPath("$.month").value(org.hamcrest.Matchers.matchesPattern("\\d{4}-\\d{2}-01")));
  }

  @Test
  void changeAddsANewRowAndKeepsTheOldOne() throws Exception {
    putJson(PATH, Map.of("monthlyLimitUsd", 20, "warnPercent", 75))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.source").value("database"))
        .andExpect(jsonPath("$.monthlyLimitUsd").value(20));
    putJson(PATH, Map.of("monthlyLimitUsd", 25.5, "warnPercent", 90))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.monthlyLimitUsd").value(25.5))
        .andExpect(jsonPath("$.warnPercent").value(90));

    assertThat(jdbc.queryForObject("SELECT count(*) FROM budget WHERE active", Integer.class))
        .isEqualTo(1);
    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM budget WHERE month_limit_usd = 20", Integer.class))
        .isPositive();
  }

  @Test
  void limitMustBePositiveAndThresholdAPercentage() throws Exception {
    putJson(PATH, Map.of("monthlyLimitUsd", 0, "warnPercent", 80))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("monthlyLimitUsd"));
    putJson(PATH, Map.of("monthlyLimitUsd", 10, "warnPercent", 101))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("warnPercent"));
  }
}
