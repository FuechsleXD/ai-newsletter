package de.fuechsle.ainewsletter.security;

import java.util.Set;

/** Realm roles of Keycloak that the app knows (docs/06-security.md, "Rollen"). */
public final class Roles {

  public static final String ADMIN = "ADMIN";
  public static final String VIEWER = "VIEWER";

  /** Only these roles become authorities; every other realm role is ignored. */
  static final Set<String> KNOWN = Set.of(ADMIN, VIEWER);

  private Roles() {}
}
