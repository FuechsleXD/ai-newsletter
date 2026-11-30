package de.fuechsle.ainewsletter.service;

import java.math.BigDecimal;

/**
 * Fields of an AI model. Provider and model name identify the model at the provider and cannot be
 * changed after creation; prices in USD per million tokens, per web search in USD.
 *
 * @param temperature only allowed if {@code supportsTemperature} (ADR-013)
 * @param longContextThresholdTokens together with both long context prices or not at all (ADR-018)
 */
public record ModelValues(
    long providerId,
    String modelName,
    String displayName,
    boolean supportsWebSearch,
    boolean supportsStructuredOutput,
    boolean supportsTemperature,
    BigDecimal temperature,
    Integer maxOutputTokens,
    BigDecimal inputPricePerMtok,
    BigDecimal outputPricePerMtok,
    BigDecimal pricePerSearchCall,
    Integer longContextThresholdTokens,
    BigDecimal longContextInputPricePerMtok,
    BigDecimal longContextOutputPricePerMtok,
    boolean active) {}
