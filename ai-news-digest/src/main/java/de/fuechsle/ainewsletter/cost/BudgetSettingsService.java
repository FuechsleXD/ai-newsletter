package de.fuechsle.ainewsletter.cost;

import de.fuechsle.ainewsletter.domain.Budget;
import de.fuechsle.ainewsletter.repository.BudgetRepository;
import java.math.BigDecimal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads and changes the monthly budget (docs/05-api.md, {@code /budget}). A change does not
 * overwrite the active row: it is switched off and a new one is added, so earlier limits stay
 * visible in the database. Without a row the defaults of {@code newsdigest.budget} apply.
 */
@Service
public class BudgetSettingsService {

  private final BudgetRepository budgets;
  private final BudgetService budget;

  public BudgetSettingsService(BudgetRepository budgets, BudgetService budget) {
    this.budgets = budgets;
    this.budget = budget;
  }

  /** Limit, threshold and spending of the current month. */
  @Transactional(readOnly = true)
  public Settings current() {
    return new Settings(budget.check(), budgets.findByActiveTrue().isPresent());
  }

  @Transactional
  public Settings update(BigDecimal monthLimitUsd, int warnPercent) {
    budgets
        .findByActiveTrue()
        .ifPresent(active -> {
          active.setActive(false);
          // Before the insert: at most one active row (partial unique index)
          budgets.saveAndFlush(active);
        });
    budgets.save(new Budget(monthLimitUsd, warnPercent));
    return current();
  }

  /**
   * @param fromDatabase whether a budget row is set; otherwise the defaults apply
   */
  public record Settings(BudgetStatus status, boolean fromDatabase) {}
}
