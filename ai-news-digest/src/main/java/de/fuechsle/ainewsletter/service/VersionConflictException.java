package de.fuechsle.ainewsletter.service;

/** The record was changed since the client loaded it (optimistic locking); answered with 409. */
public class VersionConflictException extends ConflictException {

  public VersionConflictException(String kind, long id) {
    super(kind + " " + id + " wurde inzwischen geändert; bitte neu laden");
  }

  /** Throws if the version the client sent is not the current one. */
  public static void check(String kind, long id, long expected, long current) {
    if (expected != current) {
      throw new VersionConflictException(kind, id);
    }
  }
}
