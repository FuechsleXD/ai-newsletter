package de.fuechsle.ainewsletter.metrics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.cibseven.bpm.engine.ProcessEngineException;
import org.cibseven.bpm.engine.RuntimeService;
import org.junit.jupiter.api.Test;

class IncidentMetricsTest {

  private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
  private final RuntimeService runtime = mock(RuntimeService.class, RETURNS_DEEP_STUBS);

  @Test
  void gaugeShowsTheOpenIncidentsWhenRead() {
    new IncidentMetrics(meters, runtime);
    when(runtime.createIncidentQuery().count()).thenReturn(0L, 2L);

    assertThat(meters.get(DigestMetrics.INCIDENTS_OPEN).gauge().value()).isZero();
    assertThat(meters.get(DigestMetrics.INCIDENTS_OPEN).gauge().value()).isEqualTo(2);
  }

  @Test
  void engineErrorGivesNoValueInsteadOfZero() {
    when(runtime.createIncidentQuery().count()).thenThrow(new ProcessEngineException("db down"));

    assertThat(IncidentMetrics.openIncidents(runtime)).isNaN();
  }
}
