package de.fuechsle.ainewsletter.web.schedule;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Schedule to create or change.
 *
 * @param cronExpression Spring format with seconds, e.g. {@code 0 0 7 * * MON}
 * @param timezone e.g. {@code Europe/Berlin}
 * @param version version of the loaded schedule; required when changing
 */
public record ScheduleRequest(
    @NotBlank @Size(max = 100) String name,
    @NotBlank @Size(max = 100) String cronExpression,
    @NotBlank @Size(max = 64) String timezone,
    Long version) {}
