package de.fuechsle.ainewsletter.config;

import de.fuechsle.ainewsletter.security.Roles;
import java.util.ArrayList;
import java.util.List;
import org.cibseven.bpm.engine.impl.cfg.ProcessEngineConfigurationImpl;
import org.cibseven.bpm.spring.boot.starter.configuration.CamundaProcessEngineConfiguration;
import org.springframework.stereotype.Component;

/**
 * Applies the process defaults from {@link NewsDigestProperties} to the embedded CIB seven engine,
 * so they are defined in one place (docs/12-defaults.md). Static engine settings (schema, table
 * prefix, no schema update) are in application.yml.
 *
 * <p>Authorization checks of the engine are on (roadmap 25): they apply to engine REST requests,
 * where user and groups come from the Keycloak token (security.EngineAuthenticationProvider), and
 * the group {@code ADMIN} may do everything. The app's own process code runs without an engine user
 * and is not checked.
 */
@Component
public class ProcessEngineSettings implements CamundaProcessEngineConfiguration {

  private final NewsDigestProperties.Process process;

  public ProcessEngineSettings(NewsDigestProperties properties) {
    this.process = properties.process();
  }

  @Override
  public void preInit(ProcessEngineConfigurationImpl configuration) {
    configuration.setHistoryTimeToLive("P" + process.historyTimeToLive().toDays() + "D");
    configuration.setFailedJobRetryTimeCycle(process.externalTaskRetryCycle());
    configuration.setAuthorizationEnabled(true);
    configuration.setAdminGroups(new ArrayList<>(List.of(Roles.ADMIN)));
  }

  @Override
  public void postInit(ProcessEngineConfigurationImpl configuration) {
    configuration.getJobExecutor().setLockTimeInMillis((int) process.jobLockTime().toMillis());
  }
}
