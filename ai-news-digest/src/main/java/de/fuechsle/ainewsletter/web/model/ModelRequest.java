package de.fuechsle.ainewsletter.web.model;

import de.fuechsle.ainewsletter.service.ModelValues;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * AI model to create or change; prices in USD per million tokens, per web search in USD.
 *
 * @param providerId fixed after creation
 * @param modelName model ID at the provider, e.g. {@code claude-sonnet-5-5}; fixed after creation
 * @param temperature 0 to 2, only if {@code supportsTemperature}
 * @param pricePerSearchCall required if {@code supportsWebSearch}
 * @param longContextThresholdTokens together with both long context prices or not at all
 * @param active {@code null} means active
 * @param version version of the loaded model; required when changing
 */
public record ModelRequest(
    @NotNull Long providerId,
    @NotBlank @Size(max = 200) String modelName,
    @NotBlank @Size(max = 200) String displayName,
    @NotNull Boolean supportsWebSearch,
    @NotNull Boolean supportsStructuredOutput,
    @NotNull Boolean supportsTemperature,
    @DecimalMin("0") @DecimalMax("2") @Digits(integer = 1, fraction = 2) BigDecimal temperature,
    @Positive Integer maxOutputTokens,
    @NotNull @DecimalMin("0") @Digits(integer = 6, fraction = 6) BigDecimal inputPricePerMtok,
    @NotNull @DecimalMin("0") @Digits(integer = 6, fraction = 6) BigDecimal outputPricePerMtok,
    @DecimalMin("0") @Digits(integer = 6, fraction = 6) BigDecimal pricePerSearchCall,
    @Positive Integer longContextThresholdTokens,
    @DecimalMin("0") @Digits(integer = 6, fraction = 6) BigDecimal longContextInputPricePerMtok,
    @DecimalMin("0") @Digits(integer = 6, fraction = 6) BigDecimal longContextOutputPricePerMtok,
    Boolean active,
    Long version) {

  ModelValues values() {
    return new ModelValues(
        providerId,
        modelName,
        displayName,
        supportsWebSearch,
        supportsStructuredOutput,
        supportsTemperature,
        temperature,
        maxOutputTokens,
        inputPricePerMtok,
        outputPricePerMtok,
        pricePerSearchCall,
        longContextThresholdTokens,
        longContextInputPricePerMtok,
        longContextOutputPricePerMtok,
        !Boolean.FALSE.equals(active));
  }
}
