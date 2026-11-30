package de.fuechsle.ainewsletter.service;

/**
 * A value of the request breaks a business rule that Bean Validation cannot check (cron expression,
 * unsuitable model, topic without models); answered with 400 and a field error (docs/05-api.md).
 * The message is shown to the user and therefore German.
 */
public class InvalidRequestException extends RuntimeException {

  private final String field;

  /**
   * @param field name of the request field, as in the JSON of the request
   */
  public InvalidRequestException(String field, String message) {
    super(message);
    this.field = field;
  }

  public String field() {
    return field;
  }
}
