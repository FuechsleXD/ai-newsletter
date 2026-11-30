package de.fuechsle.ainewsletter.metrics;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.cibseven.bpm.engine.RuntimeService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Gauge {@code bpm.incidents.open}: open incidents of the engine, read whenever the metrics are
 * published. The alarm {@code incident-open} fires at one or more.
 */
@Component
class IncidentMetrics {

  private static final Logger log = LoggerFactory.getLogger(IncidentMetrics.class);

  IncidentMetrics(MeterRegistry meters, RuntimeService runtime) {
    Gauge.builder(DigestMetrics.INCIDENTS_OPEN, runtime, IncidentMetrics::openIncidents)
        .description("Open incidents of the process engine")
        .strongReference(true)
        .register(meters);
  }

  /** Number of open incidents; NaN (not sent) if the engine cannot be asked. */
  static double openIncidents(RuntimeService runtime) {
    try {
      return runtime.createIncidentQuery().count();
    } catch (RuntimeException e) {
      log.warn("Open incidents could not be counted: {}", e.getMessage());
      return Double.NaN;
    }
  }
}
