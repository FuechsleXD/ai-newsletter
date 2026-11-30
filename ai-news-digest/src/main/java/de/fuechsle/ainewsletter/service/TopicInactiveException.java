package de.fuechsle.ainewsletter.service;

/** A manual run of an inactive topic is not started; it may lack models or recipients (409). */
public class TopicInactiveException extends ConflictException {

  public TopicInactiveException(long topicId) {
    super("Topic " + topicId + " ist nicht aktiv; zuerst einschalten");
  }
}
