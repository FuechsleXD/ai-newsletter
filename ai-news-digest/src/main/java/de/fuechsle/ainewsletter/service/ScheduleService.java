package de.fuechsle.ainewsletter.service;

import de.fuechsle.ainewsletter.domain.Schedule;
import de.fuechsle.ainewsletter.repository.ScheduleRepository;
import de.fuechsle.ainewsletter.repository.TopicRepository;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Schedules (cron expression and time zone) that topics run on. A schedule has no active flag; it
 * can be deleted once no topic uses it. Every change reloads the scheduler (docs/05-api.md).
 */
@Service
public class ScheduleService {

  static final String KIND = "Zeitplan";

  /** Number of upcoming runs in the preview. */
  static final int PREVIEW_COUNT = 5;

  private final ScheduleRepository schedules;
  private final TopicRepository topics;
  private final ApplicationEventPublisher events;
  private final Clock clock;

  public ScheduleService(
      ScheduleRepository schedules,
      TopicRepository topics,
      ApplicationEventPublisher events,
      Clock clock) {
    this.schedules = schedules;
    this.topics = topics;
    this.events = events;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public Page<Schedule> list(Pageable pageable) {
    return schedules.findAll(pageable);
  }

  @Transactional(readOnly = true)
  public Schedule get(long id) {
    return schedules.findById(id).orElseThrow(() -> new ResourceNotFoundException(KIND, id));
  }

  @Transactional
  public Schedule create(String name, String cronExpression, String timezone) {
    validate(cronExpression, timezone);
    if (schedules.existsByName(name)) {
      throw nameTaken(name);
    }
    return schedules.save(new Schedule(name, cronExpression, timezone));
  }

  @Transactional
  public Schedule update(
      long id, long version, String name, String cronExpression, String timezone) {
    Schedule schedule = get(id);
    VersionConflictException.check(KIND, id, version, schedule.getVersion());
    validate(cronExpression, timezone);
    if (schedules.existsByNameAndIdNot(name, id)) {
      throw nameTaken(name);
    }
    schedule.setName(name);
    schedule.setCronExpression(cronExpression);
    schedule.setTimezone(timezone);
    events.publishEvent(new ScheduleConfigChangedEvent());
    return schedule;
  }

  /** Deletes the schedule; a schedule that a topic uses cannot be deleted. */
  @Transactional
  public void delete(long id) {
    Schedule schedule = get(id);
    if (topics.existsByScheduleId(id)) {
      throw new ResourceConflictException(
          KIND + " \"" + schedule.getName() + "\" wird noch von einem Topic verwendet");
    }
    schedules.delete(schedule);
  }

  /** The next runs of a cron expression in its time zone, starting now. */
  public List<Instant> preview(String cronExpression, String timezone) {
    validate(cronExpression, timezone);
    CronExpression cron = CronExpression.parse(cronExpression);
    List<Instant> next = new ArrayList<>();
    ZonedDateTime current = ZonedDateTime.now(clock.withZone(ZoneId.of(timezone)));
    for (int i = 0; i < PREVIEW_COUNT; i++) {
      current = cron.next(current);
      if (current == null) {
        break;
      }
      next.add(current.toInstant());
    }
    return next;
  }

  /** Checks the cron expression (Spring format with seconds) and the time zone. */
  static void validate(String cronExpression, String timezone) {
    if (cronExpression == null || !CronExpression.isValidExpression(cronExpression)) {
      throw new InvalidRequestException(
          "cronExpression",
          "Ungültiger Cron-Ausdruck; erwartet werden sechs Felder mit Sekunden, z. B. 0 0 7 * * MON");
    }
    try {
      ZoneId.of(timezone);
    } catch (DateTimeException | NullPointerException e) {
      throw new InvalidRequestException(
          "timezone", "Unbekannte Zeitzone; erwartet wird z. B. Europe/Berlin");
    }
  }

  private static ResourceConflictException nameTaken(String name) {
    return new ResourceConflictException("Der Name \"" + name + "\" ist schon vergeben");
  }
}
