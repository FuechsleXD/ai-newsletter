package de.fuechsle.ainewsletter.metrics;

import static org.assertj.core.api.Assertions.assertThat;

import de.fuechsle.ainewsletter.domain.NewsItemStatus;
import de.fuechsle.ainewsletter.domain.RunStatus;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class DigestMetricsTest {

  private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
  private final DigestMetrics metrics = new DigestMetrics(meters);

  @AfterEach
  void clearSynchronization() {
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.clearSynchronization();
    }
  }

  @Test
  void finishedRunIsCountedWithTopicStatusAndDuration() {
    metrics.runFinished("Java", RunStatus.FAILED, Duration.ofMinutes(12));

    assertThat(
            meters
                .get(DigestMetrics.RUN)
                .tags("topic", "Java", "status", "FAILED")
                .counter()
                .count())
        .isEqualTo(1);
    assertThat(
            meters
                .get(DigestMetrics.RUN_DURATION)
                .tag("topic", "Java")
                .timer()
                .totalTime(TimeUnit.MINUTES))
        .isEqualTo(12);
  }

  @Test
  void finishedRunInATransactionIsCountedOnlyAfterTheCommit() {
    TransactionSynchronizationManager.initSynchronization();

    metrics.runFinished("Java", RunStatus.COMPLETED, Duration.ofMinutes(1));

    assertThat(meters.find(DigestMetrics.RUN).counter()).isNull();
    List<TransactionSynchronization> synchronizations =
        TransactionSynchronizationManager.getSynchronizations();
    synchronizations.forEach(TransactionSynchronization::afterCommit);
    assertThat(meters.get(DigestMetrics.RUN).tag("status", "COMPLETED").counter().count())
        .isEqualTo(1);
  }

  @Test
  void rolledBackRunEndIsNotCounted() {
    TransactionSynchronizationManager.initSynchronization();

    metrics.runFinished("Java", RunStatus.COMPLETED, Duration.ofMinutes(1));
    TransactionSynchronizationManager.getSynchronizations()
        .forEach(sync -> sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));

    assertThat(meters.find(DigestMetrics.RUN).counter()).isNull();
  }

  @Test
  void newsItemsAreCountedPerStatus() {
    metrics.newsItems(
        List.of(NewsItemStatus.VALID, NewsItemStatus.VALID, NewsItemStatus.UNREACHABLE));

    assertThat(meters.get(DigestMetrics.NEWS_ITEMS).tag("status", "VALID").counter().count())
        .isEqualTo(2);
    assertThat(meters.get(DigestMetrics.NEWS_ITEMS).tag("status", "UNREACHABLE").counter().count())
        .isEqualTo(1);
  }

  @Test
  void mailDeliveriesAreCountedByOutcome() {
    metrics.mailDelivery(true);
    metrics.mailDelivery(true);
    metrics.mailDelivery(false);

    assertThat(meters.get(DigestMetrics.MAIL_DELIVERY).tag("outcome", "sent").counter().count())
        .isEqualTo(2);
    assertThat(meters.get(DigestMetrics.MAIL_DELIVERY).tag("outcome", "failed").counter().count())
        .isEqualTo(1);
  }

  @Test
  void budgetWarningIsCounted() {
    metrics.budgetWarning();

    assertThat(meters.get(DigestMetrics.BUDGET_WARNING).counter().count()).isEqualTo(1);
  }

  @Test
  void everyAppMetricHasAnExportedPrefix() {
    for (String name :
        List.of(
            DigestMetrics.RUN,
            DigestMetrics.RUN_DURATION,
            DigestMetrics.AI_CALL_DURATION,
            DigestMetrics.AI_TOKENS,
            DigestMetrics.AI_COST,
            DigestMetrics.NEWS_ITEMS,
            DigestMetrics.MAIL_DELIVERY,
            DigestMetrics.BUDGET_WARNING,
            DigestMetrics.INCIDENTS_OPEN,
            "digest.run.skipped")) {
      assertThat(DigestMetrics.PREFIXES).anyMatch(name::startsWith);
    }
  }
}
