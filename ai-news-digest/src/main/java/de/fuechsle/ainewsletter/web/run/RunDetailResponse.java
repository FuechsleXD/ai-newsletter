package de.fuechsle.ainewsletter.web.run;

import de.fuechsle.ainewsletter.cost.CostCalculator;
import de.fuechsle.ainewsletter.domain.AggregationResult;
import de.fuechsle.ainewsletter.domain.MailDelivery;
import de.fuechsle.ainewsletter.domain.MailDeliveryStatus;
import de.fuechsle.ainewsletter.domain.NewsItem;
import de.fuechsle.ainewsletter.domain.NewsItemStatus;
import de.fuechsle.ainewsletter.domain.ProviderResult;
import de.fuechsle.ainewsletter.domain.ProviderResultStatus;
import de.fuechsle.ainewsletter.service.RunQueryService.RunDetails;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * A run with everything that belongs to it (docs/05-api.md, {@code GET /runs/{id}}). Raw model
 * answers and search traces are not part of it; they stay in the database and the eval export.
 *
 * @param totalCostUsd research and aggregation, including estimates
 * @param aggregation {@code null} if the run did not get that far
 */
public record RunDetailResponse(
    RunResponse run,
    String aggregatorModelName,
    String currency,
    BigDecimal totalCostUsd,
    List<ModelResult> results,
    List<NewsItemResult> newsItems,
    Aggregation aggregation,
    List<Delivery> deliveries) {

  static RunDetailResponse from(RunDetails details) {
    List<ModelResult> results = details.results().stream().map(ModelResult::from).toList();
    Aggregation aggregation = details.aggregation().map(Aggregation::from).orElse(null);
    BigDecimal total =
        Stream.concat(
                results.stream().map(ModelResult::costUsd),
                Stream.ofNullable(aggregation).map(Aggregation::costUsd))
            .filter(Objects::nonNull)
            .reduce(BigDecimal.ZERO.setScale(CostCalculator.SCALE), BigDecimal::add);
    return new RunDetailResponse(
        RunResponse.from(details.run()),
        details.run().getAggregatorModel().getDisplayName(),
        "USD",
        total,
        results,
        details.newsItems().stream().map(NewsItemResult::from).toList(),
        aggregation,
        details.deliveries().stream().map(Delivery::from).toList());
  }

  /** Research of one model; tokens and cost are {@code null} if no call was made. */
  public record ModelResult(
      long modelId,
      String modelName,
      String providerCode,
      ProviderResultStatus status,
      Integer inputTokens,
      Integer outputTokens,
      Integer webSearches,
      BigDecimal costUsd,
      boolean costEstimated,
      long durationMs,
      String errorMessage) {

    static ModelResult from(ProviderResult result) {
      return new ModelResult(
          result.getModel().getId(),
          result.getModel().getDisplayName(),
          result.getModel().getProvider().getCode(),
          result.getStatus(),
          result.getInputTokens(),
          result.getOutputTokens(),
          result.getSearchCalls(),
          result.getCostUsd(),
          result.isCostEstimated(),
          result.getDurationMs(),
          result.getErrorMessage());
    }
  }

  /** A news item with the result of the check. */
  public record NewsItemResult(
      long id,
      String modelName,
      String headline,
      String summary,
      String url,
      java.time.LocalDate publishedAt,
      NewsItemStatus status) {

    static NewsItemResult from(NewsItem item) {
      return new NewsItemResult(
          item.getId(),
          item.getProviderResult().getModel().getDisplayName(),
          item.getHeadline(),
          item.getSummary(),
          item.getUrl(),
          item.getPublishedAt(),
          item.getStatus());
    }
  }

  public record Aggregation(
      long modelId,
      String modelName,
      int inputTokens,
      int outputTokens,
      BigDecimal costUsd,
      boolean costEstimated,
      long durationMs) {

    static Aggregation from(AggregationResult result) {
      return new Aggregation(
          result.getModel().getId(),
          result.getModel().getDisplayName(),
          result.getInputTokens(),
          result.getOutputTokens(),
          result.getCostUsd(),
          result.isCostEstimated(),
          result.getDurationMs());
    }
  }

  /** Mail to one recipient. */
  public record Delivery(
      long recipientId,
      String email,
      MailDeliveryStatus status,
      Instant sentAt,
      String errorMessage) {

    static Delivery from(MailDelivery delivery) {
      return new Delivery(
          delivery.getRecipient().getId(),
          delivery.getRecipient().getEmail(),
          delivery.getStatus(),
          delivery.getSentAt(),
          delivery.getErrorMessage());
    }
  }
}
