package de.fuechsle.ainewsletter.process;

import de.fuechsle.ainewsletter.config.NewsDigestProperties;
import de.fuechsle.ainewsletter.cost.BudgetService;
import de.fuechsle.ainewsletter.domain.DigestRun;
import de.fuechsle.ainewsletter.domain.Topic;
import de.fuechsle.ainewsletter.repository.DigestRunRepository;
import de.fuechsle.ainewsletter.repository.TopicRepository;
import de.fuechsle.ainewsletter.service.BudgetExceededException;
import de.fuechsle.ainewsletter.service.RateLimitExceededException;
import de.fuechsle.ainewsletter.service.TopicInactiveException;
import de.fuechsle.ainewsletter.service.TopicNotFoundException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.stereotype.Service;

/**
 * Manual start of a run over the API (docs/05-api.md, {@code POST /topics/{id}/runs}). Before the
 * process starts, the request is checked in this order: topic exists (404) and is active (409),
 * budget not reached (422), at most {@code newsdigest.run.max-manual-runs-per-topic-per-hour} runs
 * of the topic in the last hour (429), no run active (409, {@link DigestProcessStarter}).
 *
 * <p>The rate limit counts every run of the topic in the last hour, also scheduled ones: the run
 * does not record how it was started, and scheduled runs are rare.
 */
@Service
public class ManualRunService {

  static final Duration WINDOW = Duration.ofHours(1);

  private final TopicRepository topics;
  private final DigestRunRepository runs;
  private final BudgetService budget;
  private final DigestProcessStarter starter;
  private final int maxRunsPerHour;
  private final Clock clock;

  public ManualRunService(
      TopicRepository topics,
      DigestRunRepository runs,
      BudgetService budget,
      DigestProcessStarter starter,
      NewsDigestProperties properties,
      Clock clock) {
    this.topics = topics;
    this.runs = runs;
    this.budget = budget;
    this.starter = starter;
    this.maxRunsPerHour = properties.run().maxManualRunsPerTopicPerHour();
    this.clock = clock;
  }

  /** Starts the run and returns its IDs. */
  public StartedRun start(long topicId) {
    Topic topic = topics.findById(topicId).orElseThrow(() -> new TopicNotFoundException(topicId));
    if (!topic.isActive()) {
      throw new TopicInactiveException(topicId);
    }
    if (budget.check().exhausted()) {
      throw new BudgetExceededException();
    }
    Instant windowStart = clock.instant().minus(WINDOW);
    if (runs.countByTopicIdAndStartedAtAfter(topicId, windowStart) >= maxRunsPerHour) {
      Duration retryAfter =
          runs.findFirstByTopicIdAndStartedAtAfterOrderByStartedAt(topicId, windowStart)
              .map(oldest -> Duration.between(windowStart, oldest.getStartedAt()))
              .orElse(WINDOW);
      throw new RateLimitExceededException(maxRunsPerHour, retryAfter);
    }
    String processInstanceId = starter.start(topicId);
    DigestRun run = runs.findByProcessInstanceId(processInstanceId).orElseThrow();
    return new StartedRun(run.getId(), processInstanceId);
  }

  public record StartedRun(long runId, String processInstanceId) {}
}
