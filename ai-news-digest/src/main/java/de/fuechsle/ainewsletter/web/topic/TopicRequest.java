package de.fuechsle.ainewsletter.web.topic;

import de.fuechsle.ainewsletter.service.TopicValues;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Topic to create or change. Research models and recipients are set with their own endpoints;
 * therefore a new topic starts inactive and is switched on once both are set.
 *
 * @param initialLookbackDays days of the first run; {@code null} uses the default
 * @param active {@code null} means inactive
 * @param version version of the loaded topic; required when changing
 */
public record TopicRequest(
    @NotBlank @Size(max = 200) String name,
    @Size(max = 2000) String description,
    @Positive Integer initialLookbackDays,
    @NotNull Long scheduleId,
    @NotNull Long aggregatorModelId,
    Boolean active,
    Long version) {

  TopicValues values() {
    return new TopicValues(
        name,
        description,
        initialLookbackDays,
        scheduleId,
        aggregatorModelId,
        Boolean.TRUE.equals(active));
  }
}
