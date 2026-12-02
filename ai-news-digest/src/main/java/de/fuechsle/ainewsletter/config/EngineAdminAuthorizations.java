package de.fuechsle.ainewsletter.config;

import de.fuechsle.ainewsletter.security.Roles;
import org.cibseven.bpm.engine.AuthorizationService;
import org.cibseven.bpm.engine.authorization.Authorization;
import org.cibseven.bpm.engine.authorization.Permissions;
import org.cibseven.bpm.engine.authorization.Resource;
import org.cibseven.bpm.engine.authorization.Resources;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Rights of the engine group {@code ADMIN} (roadmap 25): with authorization checks on, CIB seven
 * filters every query by stored authorizations, also for its admin groups. Like the setup of the
 * classic webapps does for {@code camunda-admin}, this grants {@code ADMIN} all permissions on all
 * resources once (idempotent, on every start). Other groups get nothing, so a {@code VIEWER} sees
 * no engine data even if a request got past the security chain.
 */
@Component
public class EngineAdminAuthorizations implements ApplicationRunner {

  static final String ANY = Authorization.ANY;

  private static final Logger log = LoggerFactory.getLogger(EngineAdminAuthorizations.class);

  private final AuthorizationService authorizations;

  public EngineAdminAuthorizations(AuthorizationService authorizations) {
    this.authorizations = authorizations;
  }

  @Override
  public void run(ApplicationArguments args) {
    int created = 0;
    for (Resource resource : Resources.values()) {
      if (grantAllIfMissing(resource)) {
        created++;
      }
    }
    if (created > 0) {
      log.info("Granted all engine permissions to group {} on {} resources", Roles.ADMIN, created);
    }
  }

  private boolean grantAllIfMissing(Resource resource) {
    long existing =
        authorizations
            .createAuthorizationQuery()
            .groupIdIn(Roles.ADMIN)
            .resourceType(resource)
            .resourceId(ANY)
            .count();
    if (existing > 0) {
      return false;
    }
    Authorization grant = authorizations.createNewAuthorization(Authorization.AUTH_TYPE_GRANT);
    grant.setGroupId(Roles.ADMIN);
    grant.setResource(resource);
    grant.setResourceId(ANY);
    grant.addPermission(Permissions.ALL);
    authorizations.saveAuthorization(grant);
    return true;
  }
}
