package de.fuechsle.ainewsletter.service;

import de.fuechsle.ainewsletter.domain.AiModel;
import de.fuechsle.ainewsletter.domain.Recipient;
import de.fuechsle.ainewsletter.domain.Schedule;
import de.fuechsle.ainewsletter.domain.Topic;
import de.fuechsle.ainewsletter.repository.AiModelRepository;
import de.fuechsle.ainewsletter.repository.RecipientRepository;
import de.fuechsle.ainewsletter.repository.ScheduleRepository;
import de.fuechsle.ainewsletter.repository.TopicRepository;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Topics with their schedule, aggregator model, research models and recipients (docs/05-api.md). An
 * active topic must be able to run: an aggregator with structured output, at least one research
 * model with web search and at least one active recipient, all active with an active provider.
 * Changes reload the scheduler.
 */
@Service
public class TopicService {

  static final String KIND = "Topic";

  private final TopicRepository topics;
  private final ScheduleRepository schedules;
  private final AiModelRepository models;
  private final RecipientRepository recipients;
  private final ApplicationEventPublisher events;

  public TopicService(
      TopicRepository topics,
      ScheduleRepository schedules,
      AiModelRepository models,
      RecipientRepository recipients,
      ApplicationEventPublisher events) {
    this.topics = topics;
    this.schedules = schedules;
    this.models = models;
    this.recipients = recipients;
    this.events = events;
  }

  @Transactional(readOnly = true)
  public Page<Topic> list(Pageable pageable) {
    return topics.findAllBy(pageable);
  }

  @Transactional(readOnly = true)
  public Topic get(long id) {
    return topics.findDetailedById(id).orElseThrow(() -> new TopicNotFoundException(id));
  }

  /** Creates the topic; it can only be active if it already has models and recipients. */
  @Transactional
  public Topic create(TopicValues values) {
    if (topics.existsByName(values.name())) {
      throw nameTaken(values.name());
    }
    Topic topic = new Topic(values.name(), schedule(values.scheduleId()), aggregator(values));
    apply(topic, values);
    Topic saved = topics.save(topic);
    changed();
    return saved;
  }

  @Transactional
  public Topic update(long id, long version, TopicValues values) {
    Topic topic = withAssignments(id);
    VersionConflictException.check(KIND, id, version, topic.getVersion());
    if (topics.existsByNameAndIdNot(values.name(), id)) {
      throw nameTaken(values.name());
    }
    topic.setName(values.name());
    topic.setSchedule(schedule(values.scheduleId()));
    topic.setAggregatorModel(aggregator(values));
    apply(topic, values);
    changed();
    return topic;
  }

  @Transactional
  public Topic deactivate(long id) {
    Topic topic = get(id);
    topic.setActive(false);
    changed();
    return topic;
  }

  /** IDs of the research models of the topic, ascending. */
  @Transactional(readOnly = true)
  public List<Long> modelIds(long id) {
    return ids(withAssignments(id).getModels().stream().map(AiModel::getId).toList());
  }

  /** Replaces the research models; each must be active, with web search and an active provider. */
  @Transactional
  public List<Long> setModels(long id, Set<Long> modelIds) {
    Topic topic = withAssignments(id);
    List<AiModel> chosen = models.findAllById(modelIds);
    requireAllFound("Modell", modelIds, chosen.stream().map(AiModel::getId).toList(), "modelIds");
    for (AiModel model : chosen) {
      if (!usableForResearch(model)) {
        throw new InvalidRequestException(
            "modelIds",
            "Modell \""
                + model.getDisplayName()
                + "\" ist nicht aktiv, hat keinen aktiven Anbieter oder keine Websuche");
      }
    }
    topic.getModels().clear();
    topic.getModels().addAll(chosen);
    checkRunnable(topic);
    changed();
    return modelIds(topic);
  }

  /** IDs of the recipients of the topic, ascending. */
  @Transactional(readOnly = true)
  public List<Long> recipientIds(long id) {
    return ids(withAssignments(id).getRecipients().stream().map(Recipient::getId).toList());
  }

  /** Replaces the recipients; each must be active. */
  @Transactional
  public List<Long> setRecipients(long id, Set<Long> recipientIds) {
    Topic topic = withAssignments(id);
    List<Recipient> chosen = recipients.findAllById(recipientIds);
    requireAllFound(
        "Empfänger", recipientIds, chosen.stream().map(Recipient::getId).toList(), "recipientIds");
    for (Recipient recipient : chosen) {
      if (!recipient.isActive()) {
        throw new InvalidRequestException(
            "recipientIds", "Empfänger " + recipient.getId() + " ist nicht aktiv");
      }
    }
    topic.getRecipients().clear();
    topic.getRecipients().addAll(chosen);
    checkRunnable(topic);
    return ids(topic.getRecipients().stream().map(Recipient::getId).toList());
  }

  /**
   * Ensures that every active topic can still run after a model change: its aggregator stays and it
   * keeps at least one research model.
   *
   * @param what German description of the change for the message, e.g. {@code Modell "X"}
   * @param lostAsAggregator models that can no longer aggregate after the change
   * @param lostForResearch models that can no longer research after the change
   * @throws ResourceConflictException naming the topics that would break
   */
  @Transactional(readOnly = true)
  public void ensureActiveTopicsKeepRunning(
      String what, Predicate<AiModel> lostAsAggregator, Predicate<AiModel> lostForResearch) {
    List<String> broken =
        topics.findActiveWithModels().stream()
            .filter(topic ->
                lostAsAggregator.test(topic.getAggregatorModel())
                    || losesAllResearchModels(topic, lostForResearch))
            .map(Topic::getName)
            .toList();
    if (!broken.isEmpty()) {
      throw new ResourceConflictException(
          what + " wird von aktiven Topics benötigt: " + String.join(", ", broken));
    }
  }

  /** Whether the topic has research models now and none of them would be left. */
  private static boolean losesAllResearchModels(Topic topic, Predicate<AiModel> lost) {
    List<AiModel> usable =
        topic.getModels().stream().filter(TopicService::usableForResearch).toList();
    return !usable.isEmpty() && usable.stream().allMatch(lost);
  }

  static boolean usableAsAggregator(AiModel model) {
    return model.isActive() && model.getProvider().isActive() && model.isSupportsStructuredOutput();
  }

  static boolean usableForResearch(AiModel model) {
    return model.isActive() && model.getProvider().isActive() && model.isSupportsWebSearch();
  }

  private void apply(Topic topic, TopicValues values) {
    topic.setDescription(values.description());
    topic.setInitialLookbackDays(values.initialLookbackDays());
    topic.setActive(values.active());
    checkRunnable(topic);
  }

  /** An active topic needs research models and active recipients. */
  private static void checkRunnable(Topic topic) {
    if (!topic.isActive()) {
      return;
    }
    if (topic.getModels().stream().noneMatch(TopicService::usableForResearch)) {
      throw new InvalidRequestException(
          "active", "Ein aktives Topic braucht mindestens ein Recherche-Modell");
    }
    if (topic.getRecipients().stream().noneMatch(Recipient::isActive)) {
      throw new InvalidRequestException(
          "active", "Ein aktives Topic braucht mindestens einen aktiven Empfänger");
    }
  }

  private Topic withAssignments(long id) {
    return topics.findWithAssignments(id).orElseThrow(() -> new TopicNotFoundException(id));
  }

  private Schedule schedule(long id) {
    return schedules
        .findById(id)
        .orElseThrow(
            () -> new InvalidRequestException("scheduleId", "Zeitplan " + id + " existiert nicht"));
  }

  private AiModel aggregator(TopicValues values) {
    AiModel model =
        models
            .findWithProvider(values.aggregatorModelId())
            .orElseThrow(() ->
                new InvalidRequestException(
                    "aggregatorModelId",
                    "Modell " + values.aggregatorModelId() + " existiert nicht"));
    if (!usableAsAggregator(model)) {
      throw new InvalidRequestException(
          "aggregatorModelId",
          "Modell \""
              + model.getDisplayName()
              + "\" ist nicht aktiv, hat keinen aktiven Anbieter oder keine strukturierte Ausgabe");
    }
    return model;
  }

  private static void requireAllFound(
      String kind, Collection<Long> requested, Collection<Long> found, String field) {
    for (Long id : requested) {
      if (!found.contains(id)) {
        throw new InvalidRequestException(field, kind + " " + id + " existiert nicht");
      }
    }
  }

  private List<Long> modelIds(Topic topic) {
    return ids(topic.getModels().stream().map(AiModel::getId).toList());
  }

  private static List<Long> ids(List<Long> ids) {
    return ids.stream().sorted(Comparator.naturalOrder()).toList();
  }

  private void changed() {
    events.publishEvent(new ScheduleConfigChangedEvent());
  }

  private static ResourceConflictException nameTaken(String name) {
    return new ResourceConflictException("Der Name \"" + name + "\" ist schon vergeben");
  }
}
