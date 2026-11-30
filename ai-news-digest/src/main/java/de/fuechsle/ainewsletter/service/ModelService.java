package de.fuechsle.ainewsletter.service;

import de.fuechsle.ainewsletter.domain.AiModel;
import de.fuechsle.ainewsletter.domain.AiProvider;
import de.fuechsle.ainewsletter.repository.AiModelRepository;
import de.fuechsle.ainewsletter.repository.AiProviderRepository;
import java.util.Objects;
import java.util.stream.Stream;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * AI models with capabilities and prices (docs/05-api.md). A change that would leave an active
 * topic without its aggregator or without any research model is rejected with 409.
 */
@Service
public class ModelService {

  static final String KIND = "Modell";

  private final AiModelRepository models;
  private final AiProviderRepository providers;
  private final TopicService topics;

  public ModelService(
      AiModelRepository models, AiProviderRepository providers, TopicService topics) {
    this.models = models;
    this.providers = providers;
    this.topics = topics;
  }

  /** Models with their provider; each filter applies only if it is not {@code null}. */
  @Transactional(readOnly = true)
  public Page<AiModel> list(
      Long providerId, Boolean webSearch, Boolean structuredOutput, Pageable pageable) {
    return models.findFiltered(providerId, webSearch, structuredOutput, pageable);
  }

  @Transactional(readOnly = true)
  public AiModel get(long id) {
    return models.findWithProvider(id).orElseThrow(() -> new ResourceNotFoundException(KIND, id));
  }

  @Transactional
  public AiModel create(ModelValues values) {
    AiProvider provider =
        providers
            .findById(values.providerId())
            .orElseThrow(() ->
                new InvalidRequestException(
                    "providerId", "Anbieter " + values.providerId() + " existiert nicht"));
    if (models.existsByProviderIdAndModelName(provider.getId(), values.modelName())) {
      throw new ResourceConflictException(
          "Das Modell \"" + values.modelName() + "\" gibt es für diesen Anbieter schon");
    }
    validate(values);
    AiModel model =
        new AiModel(
            provider,
            values.modelName(),
            values.displayName(),
            values.supportsWebSearch(),
            values.supportsStructuredOutput(),
            values.inputPricePerMtok(),
            values.outputPricePerMtok());
    apply(model, values);
    return models.save(model);
  }

  @Transactional
  public AiModel update(long id, long version, ModelValues values) {
    AiModel model = get(id);
    VersionConflictException.check(KIND, id, version, model.getVersion());
    if (model.getProvider().getId() != values.providerId()) {
      throw new InvalidRequestException("providerId", "Der Anbieter eines Modells ist fest");
    }
    if (!model.getModelName().equals(values.modelName())) {
      throw new InvalidRequestException(
          "modelName", "Der Modellname ist fest; für ein anderes Modell ein neues anlegen");
    }
    validate(values);
    topics.ensureActiveTopicsKeepRunning(
        describe(model),
        candidate ->
            candidate.getId().equals(id) && !(values.active() && values.supportsStructuredOutput()),
        candidate ->
            candidate.getId().equals(id) && !(values.active() && values.supportsWebSearch()));
    model.setDisplayName(values.displayName());
    model.setSupportsWebSearch(values.supportsWebSearch());
    model.setSupportsStructuredOutput(values.supportsStructuredOutput());
    model.setInputPricePerMtok(values.inputPricePerMtok());
    model.setOutputPricePerMtok(values.outputPricePerMtok());
    apply(model, values);
    return model;
  }

  @Transactional
  public AiModel deactivate(long id) {
    AiModel model = get(id);
    topics.ensureActiveTopicsKeepRunning(
        describe(model),
        candidate -> candidate.getId().equals(id),
        candidate -> candidate.getId().equals(id));
    model.setActive(false);
    return model;
  }

  private static void apply(AiModel model, ModelValues values) {
    model.setMaxOutputTokens(values.maxOutputTokens());
    model.setPricePerSearchCall(values.pricePerSearchCall());
    model.setLongContextPrices(
        values.longContextThresholdTokens(),
        values.longContextInputPricePerMtok(),
        values.longContextOutputPricePerMtok());
    // Order matters: the temperature goes before switching support off, and after switching it on
    if (values.supportsTemperature()) {
      model.setSupportsTemperature(true);
      model.setTemperature(values.temperature());
    } else {
      model.setTemperature(null);
      model.setSupportsTemperature(false);
    }
    model.setActive(values.active());
  }

  /** Rules across fields; single fields are checked by Bean Validation in the request. */
  static void validate(ModelValues values) {
    if (values.temperature() != null && !values.supportsTemperature()) {
      throw new InvalidRequestException(
          "temperature", "Das Modell unterstützt keine Temperatur (supportsTemperature)");
    }
    if (values.supportsWebSearch() && values.pricePerSearchCall() == null) {
      throw new InvalidRequestException(
          "pricePerSearchCall", "Ein Modell mit Websuche braucht einen Preis pro Websuche");
    }
    long longContextValues =
        Stream.of(
                values.longContextThresholdTokens(),
                values.longContextInputPricePerMtok(),
                values.longContextOutputPricePerMtok())
            .filter(Objects::nonNull)
            .count();
    if (longContextValues != 0 && longContextValues != 3) {
      throw new InvalidRequestException(
          "longContextThresholdTokens",
          "Schwelle und beide Preise der Preisstufe für lange Prompts zusammen angeben oder keinen");
    }
  }

  private static String describe(AiModel model) {
    return KIND + " \"" + model.getDisplayName() + "\"";
  }
}
