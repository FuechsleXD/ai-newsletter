package de.fuechsle.ainewsletter.metrics;

import de.fuechsle.ainewsletter.config.NewsDigestProperties;
import io.micrometer.cloudwatch2.CloudWatchConfig;
import io.micrometer.cloudwatch2.CloudWatchMeterRegistry;
import io.micrometer.core.instrument.Clock;
import io.micrometer.core.instrument.config.MeterFilter;
import java.time.Duration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.cloudwatch.CloudWatchAsyncClient;

/**
 * Sends the app metrics to CloudWatch (profile {@code prod}, docs/11-deployment-cicd.md). Spring
 * Boot 4 has no auto-configuration for CloudWatch, so the registry is created here; it replaces the
 * local simple registry. Credentials come from the instance role, which may only write to the
 * namespace {@code NewsDigest}.
 *
 * <p>Only the app metrics ({@link DigestMetrics#PREFIXES}) are sent, because CloudWatch bills every
 * metric. On shutdown (stop of the instance after the run window) the registry sends the last
 * values before it closes.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "newsdigest.metrics.cloudwatch-enabled", havingValue = "true")
public class CloudWatchMetricsConfig {

  /** CloudWatch accepts at most this many metric values per request in Micrometer's format. */
  static final int BATCH_SIZE = 20;

  @Bean(destroyMethod = "close")
  CloudWatchAsyncClient cloudWatchAsyncClient(NewsDigestProperties properties) {
    return CloudWatchAsyncClient.builder().region(Region.of(properties.aws().region())).build();
  }

  @Bean(destroyMethod = "close")
  CloudWatchMeterRegistry cloudWatchMeterRegistry(
      NewsDigestProperties properties, CloudWatchAsyncClient client) {
    return registry(properties.metrics(), client, Clock.SYSTEM);
  }

  static CloudWatchMeterRegistry registry(
      NewsDigestProperties.Metrics metrics, CloudWatchAsyncClient client, Clock clock) {
    CloudWatchMeterRegistry registry = new CloudWatchMeterRegistry(config(metrics), clock, client);
    registry.config().meterFilter(onlyAppMetrics());
    return registry;
  }

  static CloudWatchConfig config(NewsDigestProperties.Metrics metrics) {
    return new CloudWatchConfig() {
      @Override
      public String get(String key) {
        return null;
      }

      @Override
      public String namespace() {
        return metrics.namespace();
      }

      @Override
      public Duration step() {
        return metrics.step();
      }

      @Override
      public int batchSize() {
        return BATCH_SIZE;
      }
    };
  }

  /** Lets only the app metrics through. */
  static MeterFilter onlyAppMetrics() {
    return MeterFilter.denyUnless(
        id -> DigestMetrics.PREFIXES.stream().anyMatch(id.getName()::startsWith));
  }
}
