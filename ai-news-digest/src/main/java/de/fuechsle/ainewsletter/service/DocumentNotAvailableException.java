package de.fuechsle.ainewsletter.service;

/** The run exists, but has no digest or PDF (yet): it failed, was skipped or is still running. */
public class DocumentNotAvailableException extends NotFoundException {

  public DocumentNotAvailableException(long runId, String document) {
    super("Lauf " + runId + " hat " + document);
  }
}
