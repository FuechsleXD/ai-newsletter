package de.fuechsle.ainewsletter.web.run;

import de.fuechsle.ainewsletter.domain.RunStatus;
import de.fuechsle.ainewsletter.process.ManualRunService;
import de.fuechsle.ainewsletter.process.ManualRunService.StartedRun;
import de.fuechsle.ainewsletter.render.RunDocumentService;
import de.fuechsle.ainewsletter.security.AdminOnly;
import de.fuechsle.ainewsletter.security.ViewerOrAdmin;
import de.fuechsle.ainewsletter.service.RunCancellationService;
import de.fuechsle.ainewsletter.service.RunQueryService;
import de.fuechsle.ainewsletter.web.ApiVersions;
import java.time.LocalDate;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PagedModel;
import org.springframework.data.web.SortDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Runs: list, detail, PDF, mail preview, cancel and manual start (docs/05-api.md). */
@RestController
@ViewerOrAdmin
@RequestMapping(ApiVersions.BASE)
public class RunController {

  /**
   * The mail is model output: no scripts, no requests, only inline styles; links still open (in a
   * new tab, outside the sandbox).
   */
  static final String MAIL_PREVIEW_POLICY =
      "default-src 'none'; style-src 'unsafe-inline'; img-src data:; base-uri 'none';"
          + " form-action 'none'; frame-ancestors 'self';"
          + " sandbox allow-popups allow-popups-to-escape-sandbox";

  static final String CANCEL_REASON = "Über die API abgebrochen";

  private final RunQueryService runs;
  private final RunDocumentService documents;
  private final RunCancellationService cancellation;
  private final ManualRunService manualRuns;

  public RunController(
      RunQueryService runs,
      RunDocumentService documents,
      RunCancellationService cancellation,
      ManualRunService manualRuns) {
    this.runs = runs;
    this.documents = documents;
    this.cancellation = cancellation;
    this.manualRuns = manualRuns;
  }

  /**
   * Runs, newest first; every filter is optional.
   *
   * @param from first start day (inclusive, Europe/Berlin)
   * @param to last start day (inclusive, Europe/Berlin)
   */
  @GetMapping("/runs")
  public PagedModel<RunResponse> list(
      @RequestParam(required = false) Long topicId,
      @RequestParam(required = false) RunStatus status,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @ParameterObject @SortDefault(sort = "startedAt", direction = Sort.Direction.DESC)
          Pageable pageable) {
    return new PagedModel<>(runs.list(topicId, status, from, to, pageable).map(RunResponse::from));
  }

  @GetMapping("/runs/{id}")
  public RunDetailResponse get(@PathVariable long id) {
    return RunDetailResponse.from(runs.details(id));
  }

  @GetMapping("/runs/{id}/pdf")
  public ResponseEntity<byte[]> pdf(@PathVariable long id) {
    return ResponseEntity.ok()
        .contentType(MediaType.APPLICATION_PDF)
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.inline().filename("news-digest-" + id + ".pdf").build().toString())
        .header("X-Content-Type-Options", "nosniff")
        .body(documents.pdf(id));
  }

  @GetMapping("/runs/{id}/mail-preview")
  public ResponseEntity<String> mailPreview(@PathVariable long id) {
    return ResponseEntity.ok()
        .contentType(new MediaType(MediaType.TEXT_HTML, java.nio.charset.StandardCharsets.UTF_8))
        .header("Content-Security-Policy", MAIL_PREVIEW_POLICY)
        .header("X-Content-Type-Options", "nosniff")
        .body(documents.mailHtml(id));
  }

  /** Cancels a running run; 409 if it is no longer running. */
  @AdminOnly
  @PostMapping("/runs/{id}/cancel")
  public RunResponse cancel(@PathVariable long id) {
    cancellation.cancel(id, CANCEL_REASON);
    return RunResponse.from(runs.get(id));
  }

  /** Starts a run of the topic now; the run itself goes on in the background. */
  @AdminOnly
  @PostMapping("/topics/{topicId}/runs")
  @ResponseStatus(HttpStatus.ACCEPTED)
  public StartedRun start(@PathVariable long topicId) {
    return manualRuns.start(topicId);
  }
}
