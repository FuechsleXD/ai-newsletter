package de.fuechsle.ainewsletter.service;

import java.time.Duration;

/** Too many manual runs of a topic within an hour (429, docs/05-api.md). */
public class RateLimitExceededException extends RuntimeException {

  private final Duration retryAfter;

  public RateLimitExceededException(int limit, Duration retryAfter) {
    super(
        "Höchstens "
            + limit
            + (limit == 1 ? " Lauf" : " Läufe")
            + " pro Stunde und Topic; bitte später erneut versuchen");
    this.retryAfter = retryAfter;
  }

  /** Time until the oldest run of the hour leaves the window. */
  public Duration retryAfter() {
    return retryAfter;
  }
}
