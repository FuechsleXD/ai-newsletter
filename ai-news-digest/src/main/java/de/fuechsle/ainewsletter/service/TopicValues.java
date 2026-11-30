package de.fuechsle.ainewsletter.service;

/**
 * Editable fields of a topic. Research models and recipients are set separately ({@link
 * TopicService#setModels}, {@link TopicService#setRecipients}).
 *
 * @param initialLookbackDays {@code null} uses the default ({@code newsdigest.run})
 * @param active an active topic needs an aggregator, at least one research model and at least one
 *     active recipient
 */
public record TopicValues(
    String name,
    String description,
    Integer initialLookbackDays,
    long scheduleId,
    long aggregatorModelId,
    boolean active) {}
