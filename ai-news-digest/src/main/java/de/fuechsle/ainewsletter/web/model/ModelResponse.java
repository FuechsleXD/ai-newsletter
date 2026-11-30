package de.fuechsle.ainewsletter.web.model;

import de.fuechsle.ainewsletter.domain.AiModel;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * An AI model with capabilities and prices.
 *
 * @param currency currency of all prices, always {@code USD}
 */
public record ModelResponse(
    long id,
    long providerId,
    String providerCode,
    String modelName,
    String displayName,
    boolean supportsWebSearch,
    boolean supportsStructuredOutput,
    boolean supportsTemperature,
    BigDecimal temperature,
    Integer maxOutputTokens,
    String currency,
    BigDecimal inputPricePerMtok,
    BigDecimal outputPricePerMtok,
    BigDecimal pricePerSearchCall,
    Integer longContextThresholdTokens,
    BigDecimal longContextInputPricePerMtok,
    BigDecimal longContextOutputPricePerMtok,
    boolean active,
    long version,
    Instant createdAt,
    Instant updatedAt) {

  static final String CURRENCY = "USD";

  static ModelResponse from(AiModel model) {
    return new ModelResponse(
        model.getId(),
        model.getProvider().getId(),
        model.getProvider().getCode(),
        model.getModelName(),
        model.getDisplayName(),
        model.isSupportsWebSearch(),
        model.isSupportsStructuredOutput(),
        model.isSupportsTemperature(),
        model.getTemperature(),
        model.getMaxOutputTokens(),
        CURRENCY,
        model.getInputPricePerMtok(),
        model.getOutputPricePerMtok(),
        model.getPricePerSearchCall(),
        model.getLongContextThresholdTokens(),
        model.getLongContextInputPricePerMtok(),
        model.getLongContextOutputPricePerMtok(),
        model.isActive(),
        model.getVersion(),
        model.getCreatedAt(),
        model.getUpdatedAt());
  }
}
