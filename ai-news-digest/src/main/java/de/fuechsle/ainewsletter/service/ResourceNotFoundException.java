package de.fuechsle.ainewsletter.service;

/** A configuration record does not exist, e.g. "Zeitplan 5 existiert nicht"; answered with 404. */
public class ResourceNotFoundException extends NotFoundException {

  /**
   * @param kind German name of the resource, e.g. {@code Zeitplan}
   */
  public ResourceNotFoundException(String kind, long id) {
    super(kind + " " + id + " existiert nicht");
  }
}
