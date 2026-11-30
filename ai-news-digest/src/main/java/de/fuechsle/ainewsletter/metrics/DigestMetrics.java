package de.fuechsle.ainewsletter.metrics;

import de.fuechsle.ainewsletter.domain.NewsItemStatus;
import de.fuechsle.ainewsletter.domain.RunStatus;
import de.fuechsle.ainewsletter.provider.ModelSnapshot;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * The app metrics of docs/11-deployment-cicd.md ("Monitoring"). Only meters whose names start with
 * one of {@link #PREFIXES} are sent to CloudWatch ({@link CloudWatchMetricsConfig}); the CloudWatch
 * alarms (infra/terraform/monitoring.tf) depend on the names and tags defined here.
 */
@Component
public class DigestMetrics {

  public static final String RUN = "digest.run";
  public static final String RUN_DURATION = "digest.run.duration";
  public static final String AI_CALL_DURATION = "ai.call.duration";
  public static final String AI_TOKENS = "ai.tokens";
  public static final String AI_COST = "ai.cost.usd";
  public static final String NEWS_ITEMS = "news.items";
  public static final String MAIL_DELIVERY = "mail.delivery";
  public static final String BUDGET_WARNING = "budget.warning";
  public static final String INCIDENTS_OPEN = "bpm.incidents.open";

  /** Name prefixes of the app metrics; everything else (JVM, HTTP, pool) stays local. */
  public static final List<String> PREFIXES =
      List.of("digest.", "ai.", "news.", "mail.", "budget.", "bpm.");

  /** Phase of an AI call (tag {@code phase}). */
  public enum Phase {
    RESEARCH,
    AGGREGATE;

    String tag() {
      return name().toLowerCase(Locale.ROOT);
    }
  }

  private final MeterRegistry meters;

  public DigestMetrics(MeterRegistry meters) {
    this.meters = meters;
  }

  /**
   * A run ended with the given status. Counted after the commit of the current transaction, so an
   * end that is rolled back (for example by a retried job) is not counted.
   */
  public void runFinished(String topic, RunStatus status, Duration duration) {
    afterCommit(() -> {
      Counter.builder(RUN)
          .description("Finished digest runs")
          .tag("topic", topic)
          .tag("status", status.name())
          .register(meters)
          .increment();
      Timer.builder(RUN_DURATION)
          .description("Duration of digest runs")
          .tag("topic", topic)
          .register(meters)
          .record(duration);
    });
  }

  /**
   * The calls of one model for one task (first call plus repair attempts) are done.
   *
   * @param succeeded whether the task got a valid answer
   */
  public void aiCall(
      ModelSnapshot model,
      Phase phase,
      boolean succeeded,
      Duration duration,
      long inputTokens,
      long outputTokens,
      BigDecimal costUsd) {
    String provider = model.providerCode();
    String name = model.modelName();
    Timer.builder(AI_CALL_DURATION)
        .description("Duration of the calls of one model for one task")
        .tag("provider", provider)
        .tag("model", name)
        .tag("phase", phase.tag())
        .tag("outcome", succeeded ? "success" : "failure")
        .register(meters)
        .record(duration);
    tokens(provider, name, "input", inputTokens);
    tokens(provider, name, "output", outputTokens);
    Counter.builder(AI_COST)
        .description("Cost of AI calls in USD")
        .tag("provider", provider)
        .tag("model", name)
        .register(meters)
        .increment(costUsd.doubleValue());
  }

  /** News items after the check, one per item and status. */
  public void newsItems(Collection<NewsItemStatus> statuses) {
    for (NewsItemStatus status : statuses) {
      Counter.builder(NEWS_ITEMS)
          .description("Checked news items by status")
          .tag("status", status.name())
          .register(meters)
          .increment();
    }
  }

  /** One attempt to send the digest to one recipient. */
  public void mailDelivery(boolean sent) {
    Counter.builder(MAIL_DELIVERY)
        .description("Attempts to send the digest to a recipient")
        .tag("outcome", sent ? "sent" : "failed")
        .register(meters)
        .increment();
  }

  /** The spending reached the warn threshold of the budget (once per month). */
  public void budgetWarning() {
    afterCommit(() ->
        Counter.builder(BUDGET_WARNING)
            .description("Months in which the spending reached the warn threshold")
            .register(meters)
            .increment());
  }

  private void tokens(String provider, String model, String direction, long amount) {
    Counter.builder(AI_TOKENS)
        .description("Tokens of AI calls")
        .tag("provider", provider)
        .tag("model", model)
        .tag("direction", direction)
        .register(meters)
        .increment(amount);
  }

  private static void afterCommit(Runnable action) {
    if (!TransactionSynchronizationManager.isSynchronizationActive()) {
      action.run();
      return;
    }
    TransactionSynchronizationManager.registerSynchronization(
        new TransactionSynchronization() {
          @Override
          public void afterCommit() {
            action.run();
          }
        });
  }
}
