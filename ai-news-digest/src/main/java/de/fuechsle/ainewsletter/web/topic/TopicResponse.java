package de.fuechsle.ainewsletter.web.topic;

import de.fuechsle.ainewsletter.domain.Topic;
import java.time.Instant;

/**
 * A topic; research models and recipients under {@code /topics/{id}/models} and {@code
 * /topics/{id}/recipients}.
 */
public record TopicResponse(
    long id,
    String name,
    String description,
    Integer initialLookbackDays,
    long scheduleId,
    String scheduleName,
    long aggregatorModelId,
    String aggregatorModelName,
    boolean active,
    long version,
    Instant createdAt,
    Instant updatedAt) {

  static TopicResponse from(Topic topic) {
    return new TopicResponse(
        topic.getId(),
        topic.getName(),
        topic.getDescription(),
        topic.getInitialLookbackDays(),
        topic.getSchedule().getId(),
        topic.getSchedule().getName(),
        topic.getAggregatorModel().getId(),
        topic.getAggregatorModel().getDisplayName(),
        topic.isActive(),
        topic.getVersion(),
        topic.getCreatedAt(),
        topic.getUpdatedAt());
  }
}
