package de.fuechsle.ainewsletter.service;

/**
 * A configuration change conflicts with existing data: a name is taken, or the record is still used
 * by an active topic; answered with 409.
 */
public class ResourceConflictException extends ConflictException {

  public ResourceConflictException(String message) {
    super(message);
  }
}
