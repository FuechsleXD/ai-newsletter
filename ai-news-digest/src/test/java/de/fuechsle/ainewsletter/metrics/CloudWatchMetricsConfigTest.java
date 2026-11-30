package de.fuechsle.ainewsletter.metrics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import de.fuechsle.ainewsletter.config.NewsDigestProperties;
import de.fuechsle.ainewsletter.domain.RunStatus;
import de.fuechsle.ainewsletter.support.TestProperties;
import io.micrometer.cloudwatch2.CloudWatchMeterRegistry;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MockClock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import org.cibseven.bpm.engine.RuntimeService;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.cloudwatch.CloudWatchAsyncClient;
import software.amazon.awssdk.services.cloudwatch.model.Dimension;
import software.amazon.awssdk.services.cloudwatch.model.MetricDatum;
import software.amazon.awssdk.services.cloudwatch.model.PutMetricDataRequest;
import software.amazon.awssdk.services.cloudwatch.model.PutMetricDataResponse;

/** The CloudWatch export with a mocked client; nothing is sent to AWS (golden rule 10). */
class CloudWatchMetricsConfigTest {

  private final List<PutMetricDataRequest> requests = new ArrayList<>();

  @Test
  void defaultsAreOffWithTheNamespaceOfTheInstanceRole() {
    NewsDigestProperties.Metrics metrics = TestProperties.defaults().metrics();

    assertThat(metrics.cloudwatchEnabled()).isFalse();
    assertThat(metrics.namespace()).isEqualTo("NewsDigest");
    assertThat(metrics.step()).isEqualTo(Duration.ofMinutes(1));
    assertThat(CloudWatchMetricsConfig.config(metrics).namespace()).isEqualTo("NewsDigest");
    assertThat(CloudWatchMetricsConfig.config(metrics).batchSize()).isEqualTo(20);
  }

  @Test
  void onlyAppMetricsAreSentAndTheLastValuesGoOutOnShutdown() {
    CloudWatchMeterRegistry registry =
        CloudWatchMetricsConfig.registry(
            TestProperties.with(Map.of("newsdigest.metrics.step", "1h")).metrics(),
            client(),
            new MockClock());
    DigestMetrics metrics = new DigestMetrics(registry);

    metrics.runFinished("Java", RunStatus.FAILED, Duration.ofMinutes(3));
    metrics.budgetWarning();
    RuntimeService runtime = mock(RuntimeService.class, RETURNS_DEEP_STUBS);
    when(runtime.createIncidentQuery().count()).thenReturn(1L);
    new IncidentMetrics(registry, runtime);
    Counter.builder("jvm.gc.pause.count").register(registry).increment();
    Counter.builder("http.server.requests").register(registry).increment();
    // Closing sends the values of the unfinished step (stop of the instance)
    registry.close();

    List<MetricDatum> data = requests.stream().flatMap(r -> r.metricData().stream()).toList();
    assertThat(requests).allSatisfy(r -> assertThat(r.namespace()).isEqualTo("NewsDigest"));
    assertThat(data)
        .extracting(MetricDatum::metricName)
        .allMatch(name -> DigestMetrics.PREFIXES.stream().anyMatch(name::startsWith))
        .contains("digest.run.count", "budget.warning.count", "bpm.incidents.open.value");
    // The alarm run-failed filters on this metric name and dimension
    MetricDatum failed =
        data.stream().filter(d -> d.metricName().equals("digest.run.count")).findFirst().get();
    assertThat(failed.value()).isEqualTo(1);
    assertThat(failed.dimensions())
        .extracting(Dimension::name, Dimension::value)
        .contains(tuple("status", "FAILED"), tuple("topic", "Java"));
  }

  private CloudWatchAsyncClient client() {
    CloudWatchAsyncClient client = mock(CloudWatchAsyncClient.class);
    when(client.putMetricData(any(PutMetricDataRequest.class)))
        .thenAnswer(invocation -> {
          requests.add(invocation.getArgument(0));
          return CompletableFuture.completedFuture(PutMetricDataResponse.builder().build());
        });
    return client;
  }
}
