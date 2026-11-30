package de.fuechsle.ainewsletter.web;

import de.fuechsle.ainewsletter.service.InvalidRequestException;

/** Base path and the version check of changing requests (optimistic locking, docs/05-api.md). */
public final class ApiVersions {

  /** Base path of the REST API. */
  public static final String BASE = "/api/v1";

  private ApiVersions() {}

  /**
   * The version the client loaded; a change without it would silently overwrite concurrent changes.
   */
  public static long required(Long version) {
    if (version == null) {
      throw new InvalidRequestException(
          "version", "Beim Ändern ist die Version des geladenen Datensatzes Pflicht");
    }
    return version;
  }
}
