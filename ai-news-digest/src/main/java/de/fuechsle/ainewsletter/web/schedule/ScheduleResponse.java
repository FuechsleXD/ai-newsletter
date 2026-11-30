package de.fuechsle.ainewsletter.web.schedule;

import de.fuechsle.ainewsletter.domain.Schedule;
import java.time.Instant;

public record ScheduleResponse(
    long id,
    String name,
    String cronExpression,
    String timezone,
    long version,
    Instant createdAt,
    Instant updatedAt) {

  static ScheduleResponse from(Schedule schedule) {
    return new ScheduleResponse(
        schedule.getId(),
        schedule.getName(),
        schedule.getCronExpression(),
        schedule.getTimezone(),
        schedule.getVersion(),
        schedule.getCreatedAt(),
        schedule.getUpdatedAt());
  }
}
