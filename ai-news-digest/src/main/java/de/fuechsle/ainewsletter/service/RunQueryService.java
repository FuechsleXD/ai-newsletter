package de.fuechsle.ainewsletter.service;

import de.fuechsle.ainewsletter.domain.AggregationResult;
import de.fuechsle.ainewsletter.domain.DigestRun;
import de.fuechsle.ainewsletter.domain.MailDelivery;
import de.fuechsle.ainewsletter.domain.NewsItem;
import de.fuechsle.ainewsletter.domain.ProviderResult;
import de.fuechsle.ainewsletter.domain.RunStatus;
import de.fuechsle.ainewsletter.repository.AggregationResultRepository;
import de.fuechsle.ainewsletter.repository.DigestRunRepository;
import de.fuechsle.ainewsletter.repository.MailDeliveryRepository;
import de.fuechsle.ainewsletter.repository.NewsItemRepository;
import de.fuechsle.ainewsletter.repository.ProviderResultRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads runs for the API (docs/05-api.md, {@code /runs}). Everything a response needs is loaded
 * here, because the API maps outside of the transaction (open-in-view is off).
 */
@Service
public class RunQueryService {

  /** Days of the date filter are calendar days in this zone, like the budget month. */
  static final ZoneId FILTER_ZONE = ZoneId.of("Europe/Berlin");

  private static final Instant EARLIEST = Instant.parse("1970-01-01T00:00:00Z");
  private static final Instant LATEST = Instant.parse("9999-01-01T00:00:00Z");

  private final DigestRunRepository runs;
  private final ProviderResultRepository providerResults;
  private final NewsItemRepository newsItems;
  private final AggregationResultRepository aggregations;
  private final MailDeliveryRepository deliveries;

  public RunQueryService(
      DigestRunRepository runs,
      ProviderResultRepository providerResults,
      NewsItemRepository newsItems,
      AggregationResultRepository aggregations,
      MailDeliveryRepository deliveries) {
    this.runs = runs;
    this.providerResults = providerResults;
    this.newsItems = newsItems;
    this.aggregations = aggregations;
    this.deliveries = deliveries;
  }

  /**
   * Runs with their topic; every filter is optional.
   *
   * @param from first start day (inclusive, Europe/Berlin)
   * @param to last start day (inclusive, Europe/Berlin)
   */
  @Transactional(readOnly = true)
  public Page<DigestRun> list(
      Long topicId, RunStatus status, LocalDate from, LocalDate to, Pageable pageable) {
    if (from != null && to != null && to.isBefore(from)) {
      throw new InvalidRequestException("to", "\"to\" liegt vor \"from\"");
    }
    Instant start = from == null ? EARLIEST : from.atStartOfDay(FILTER_ZONE).toInstant();
    Instant end = to == null ? LATEST : to.plusDays(1).atStartOfDay(FILTER_ZONE).toInstant();
    return runs.findFiltered(topicId, status, start, end, pageable);
  }

  @Transactional(readOnly = true)
  public DigestRun get(long id) {
    return runs.findDetailedById(id).orElseThrow(() -> new RunNotFoundException(id));
  }

  /** The run with the results of all models, the news items, the aggregation and the mails. */
  @Transactional(readOnly = true)
  public RunDetails details(long id) {
    DigestRun run = get(id);
    return new RunDetails(
        run,
        providerResults.findByRunWithModel(id),
        newsItems.findByRun(id),
        aggregations.findByRunWithModel(id),
        deliveries.findByRunWithRecipient(id));
  }

  /** A run with everything that belongs to it; all associations are loaded. */
  public record RunDetails(
      DigestRun run,
      List<ProviderResult> results,
      List<NewsItem> newsItems,
      Optional<AggregationResult> aggregation,
      List<MailDelivery> deliveries) {}
}
