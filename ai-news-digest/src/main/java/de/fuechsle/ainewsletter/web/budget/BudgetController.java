package de.fuechsle.ainewsletter.web.budget;

import de.fuechsle.ainewsletter.cost.BudgetSettingsService;
import de.fuechsle.ainewsletter.cost.BudgetSettingsService.Settings;
import de.fuechsle.ainewsletter.cost.BudgetStatus;
import de.fuechsle.ainewsletter.security.AdminOnly;
import de.fuechsle.ainewsletter.security.ViewerOrAdmin;
import de.fuechsle.ainewsletter.web.ApiVersions;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Monthly budget of the AI costs and the spending of the current month (docs/05-api.md). */
@RestController
@ViewerOrAdmin
@RequestMapping(ApiVersions.BASE + "/budget")
public class BudgetController {

  private final BudgetSettingsService budget;

  public BudgetController(BudgetSettingsService budget) {
    this.budget = budget;
  }

  @GetMapping
  public BudgetResponse get() {
    return BudgetResponse.from(budget.current());
  }

  @AdminOnly
  @PutMapping
  public BudgetResponse update(@Valid @RequestBody BudgetRequest request) {
    return BudgetResponse.from(budget.update(request.monthlyLimitUsd(), request.warnPercent()));
  }

  /**
   * @param monthlyLimitUsd more than 0
   * @param warnPercent warn threshold in percent of the limit, 1 to 100
   */
  public record BudgetRequest(
      @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 6, fraction = 6)
          BigDecimal monthlyLimitUsd,
      @NotNull @Min(1) @Max(100) Integer warnPercent) {}

  /**
   * @param source {@code database} or {@code default} (no budget set, values from the
   *     configuration)
   * @param month first day of the current month (Europe/Berlin)
   * @param exhausted the limit is reached; runs are skipped
   */
  public record BudgetResponse(
      BigDecimal monthlyLimitUsd,
      int warnPercent,
      String currency,
      String source,
      LocalDate month,
      BigDecimal spentUsd,
      int spentPercent,
      boolean warningReached,
      boolean exhausted) {

    static BudgetResponse from(Settings settings) {
      BudgetStatus status = settings.status();
      return new BudgetResponse(
          status.limitUsd(),
          status.warnPercent(),
          "USD",
          settings.fromDatabase() ? "database" : "default",
          status.month(),
          status.spentUsd(),
          status.spentPercent(),
          status.warningReached(),
          status.exhausted());
    }
  }
}
