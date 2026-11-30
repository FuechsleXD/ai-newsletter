package de.fuechsle.ainewsletter.web.cost;

import de.fuechsle.ainewsletter.cost.CostReportService;
import de.fuechsle.ainewsletter.cost.CostReportService.CostRow;
import de.fuechsle.ainewsletter.cost.CostReportService.Grouping;
import de.fuechsle.ainewsletter.security.ViewerOrAdmin;
import de.fuechsle.ainewsletter.service.InvalidRequestException;
import de.fuechsle.ainewsletter.web.ApiVersions;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Cost report by topic, model or month (docs/05-api.md, step 15). */
@RestController
@ViewerOrAdmin
@RequestMapping(ApiVersions.BASE + "/costs")
public class CostController {

  private final CostReportService costs;

  public CostController(CostReportService costs) {
    this.costs = costs;
  }

  /**
   * Costs of the runs started from {@code from} to {@code to} (both inclusive, Europe/Berlin), most
   * expensive group first.
   *
   * @param groupBy {@code topic}, {@code model} or {@code month}
   */
  @GetMapping
  public CostReportResponse report(
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(defaultValue = "topic") String groupBy) {
    if (to.isBefore(from)) {
      throw new InvalidRequestException("to", "\"to\" liegt vor \"from\"");
    }
    Grouping grouping = grouping(groupBy);
    List<CostRow> rows = costs.costs(from, to, grouping);
    BigDecimal total = rows.stream().map(CostRow::costUsd).reduce(BigDecimal.ZERO, BigDecimal::add);
    return new CostReportResponse(
        from, to, grouping.name().toLowerCase(Locale.ROOT), "USD", total, rows);
  }

  private static Grouping grouping(String value) {
    return Arrays.stream(Grouping.values())
        .filter(grouping -> grouping.name().equalsIgnoreCase(value))
        .findFirst()
        .orElseThrow(
            () -> new InvalidRequestException("groupBy", "Erlaubt sind topic, model und month"));
  }

  /**
   * @param rows one row per group: {@code key} is the topic name, the model name or the month
   *     ({@code YYYY-MM}); {@code estimatedUsd} is the part of {@code costUsd} that is estimated
   */
  public record CostReportResponse(
      LocalDate from,
      LocalDate to,
      String groupBy,
      String currency,
      BigDecimal totalUsd,
      List<CostRow> rows) {}
}
