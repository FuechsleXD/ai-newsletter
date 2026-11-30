package de.fuechsle.ainewsletter.service;

/**
 * Topics or schedules changed; the scheduler reloads right after the commit instead of waiting for
 * its next reload (docs/05-api.md, "Validierung").
 */
public record ScheduleConfigChangedEvent() {}
