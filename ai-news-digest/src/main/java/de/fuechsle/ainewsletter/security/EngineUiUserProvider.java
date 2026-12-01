package de.fuechsle.ainewsletter.security;

import jakarta.servlet.http.HttpServletRequest;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.cibseven.webapp.auth.CIBUser;
import org.cibseven.webapp.auth.OAuth2UserProvider;
import org.cibseven.webapp.auth.User;
import org.cibseven.webapp.auth.providers.JwtUserProvider;
import org.cibseven.webapp.auth.sso.SSOLogin;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Sign-in of the engine UI (roadmap 25) that does not stop the app when Keycloak is not reachable
 * at start (docs/06-security.md: the app starts without Keycloak, so scheduled runs never depend on
 * it). The provider of CIB seven fetches the realm's keys while it is created and fails the whole
 * start otherwise. Here a failed start is logged and retried every {@value #RETRY_SECONDS} s in the
 * background and before every sign-in; until then only the engine UI cannot sign anyone in.
 *
 * <p>Configured by class name: {@code cibseven.webclient.user.provider} in application.yml.
 */
public class EngineUiUserProvider extends OAuth2UserProvider {

  static final long RETRY_SECONDS = 30;

  private static final Logger log = LoggerFactory.getLogger(EngineUiUserProvider.class);

  private volatile boolean ready;
  private ScheduledExecutorService retries;

  @Override
  public void init() {
    if (tryInit()) {
      return;
    }
    retries =
        Executors.newSingleThreadScheduledExecutor(runnable -> {
          Thread thread = new Thread(runnable, "engine-ui-sign-in");
          thread.setDaemon(true);
          return thread;
        });
    retries.scheduleWithFixedDelay(this::retry, RETRY_SECONDS, RETRY_SECONDS, TimeUnit.SECONDS);
  }

  /** {@code true} once the provider could load the keys of the realm. */
  public boolean isReady() {
    return ready;
  }

  synchronized boolean tryInit() {
    if (ready) {
      return true;
    }
    try {
      super.init();
      ready = true;
      log.info("Engine UI sign-in ready");
    } catch (Exception e) {
      log.warn("Engine UI sign-in not ready yet (Keycloak not reachable?): {}", e.getMessage());
    }
    return ready;
  }

  private void retry() {
    if (tryInit() && retries != null) {
      retries.shutdown();
    }
  }

  private void requireReady() {
    if (!tryInit()) {
      throw new IllegalStateException("Engine UI sign-in not ready: Keycloak not reachable");
    }
  }

  @Override
  public void destroy() {
    if (retries != null) {
      retries.shutdownNow();
    }
    if (ready) {
      super.destroy();
    }
  }

  // Entry points of the web client: each needs the keys, so each tries the start again first

  @Override
  public User login(SSOLogin login, HttpServletRequest request) {
    requireReady();
    return super.login(login, request);
  }

  @Override
  public Object authenticateUser(HttpServletRequest request) {
    requireReady();
    return super.authenticateUser(request);
  }

  @Override
  public User parse(String token, JwtUserProvider.TokenSettings settings) {
    requireReady();
    return super.parse(token, settings);
  }

  @Override
  public String getEngineRestToken(CIBUser user) {
    requireReady();
    return super.getEngineRestToken(user);
  }
}
