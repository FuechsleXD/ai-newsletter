package de.fuechsle.ainewsletter.web.schedule;

import de.fuechsle.ainewsletter.domain.Schedule;
import de.fuechsle.ainewsletter.security.AdminOnly;
import de.fuechsle.ainewsletter.security.ViewerOrAdmin;
import de.fuechsle.ainewsletter.service.ScheduleService;
import de.fuechsle.ainewsletter.web.ApiVersions;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PagedModel;
import org.springframework.data.web.SortDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Schedules (docs/05-api.md); roles follow in roadmap step 20. */
@RestController
@ViewerOrAdmin
@RequestMapping(ApiVersions.BASE + "/schedules")
public class ScheduleController {

  private final ScheduleService schedules;

  public ScheduleController(ScheduleService schedules) {
    this.schedules = schedules;
  }

  @GetMapping
  public PagedModel<ScheduleResponse> list(
      @ParameterObject @SortDefault(sort = "name", direction = Sort.Direction.ASC)
          Pageable pageable) {
    return new PagedModel<>(schedules.list(pageable).map(ScheduleResponse::from));
  }

  @GetMapping("/{id}")
  public ScheduleResponse get(@PathVariable long id) {
    return ScheduleResponse.from(schedules.get(id));
  }

  @AdminOnly
  @PostMapping
  public ResponseEntity<ScheduleResponse> create(@Valid @RequestBody ScheduleRequest request) {
    Schedule schedule =
        schedules.create(request.name(), request.cronExpression(), request.timezone());
    return ResponseEntity.created(URI.create(ApiVersions.BASE + "/schedules/" + schedule.getId()))
        .body(ScheduleResponse.from(schedule));
  }

  @AdminOnly
  @PutMapping("/{id}")
  public ScheduleResponse update(
      @PathVariable long id, @Valid @RequestBody ScheduleRequest request) {
    return ScheduleResponse.from(
        schedules.update(
            id,
            ApiVersions.required(request.version()),
            request.name(),
            request.cronExpression(),
            request.timezone()));
  }

  /** Deletes a schedule that no topic uses; otherwise 409. */
  @AdminOnly
  @DeleteMapping("/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void delete(@PathVariable long id) {
    schedules.delete(id);
  }

  /** The next five runs, as UTC instants. */
  @GetMapping("/preview")
  public PreviewResponse preview(
      @RequestParam @NotBlank String cron, @RequestParam @NotBlank String timezone) {
    return new PreviewResponse(schedules.preview(cron, timezone));
  }

  public record PreviewResponse(List<Instant> nextRuns) {}
}
