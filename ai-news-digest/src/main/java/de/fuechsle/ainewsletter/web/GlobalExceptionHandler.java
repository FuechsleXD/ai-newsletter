package de.fuechsle.ainewsletter.web;

import de.fuechsle.ainewsletter.service.BudgetExceededException;
import de.fuechsle.ainewsletter.service.ConflictException;
import de.fuechsle.ainewsletter.service.InvalidRequestException;
import de.fuechsle.ainewsletter.service.NotFoundException;
import de.fuechsle.ainewsletter.service.RateLimitExceededException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Central error handling of the REST API (golden rule 8, docs/05-api.md "Fehlerbehandlung"): every
 * error is an RFC 9457 {@link ProblemDetail} with {@code instance} and {@code traceId} (the request
 * ID of {@link RequestIdFilter}); validation errors carry {@code errors} with field and message.
 * Database details and stack traces never leave the app; unexpected errors are logged here, and
 * only here.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  static final String INVALID_TITLE = "Ungültige Anfrage";

  @ExceptionHandler(NotFoundException.class)
  ProblemDetail notFound(NotFoundException e, HttpServletRequest request) {
    return problem(HttpStatus.NOT_FOUND, "Nicht gefunden", e.getMessage(), request);
  }

  @ExceptionHandler(ConflictException.class)
  ProblemDetail conflict(ConflictException e, HttpServletRequest request) {
    return problem(HttpStatus.CONFLICT, "Konflikt", e.getMessage(), request);
  }

  @ExceptionHandler(InvalidRequestException.class)
  ProblemDetail invalid(InvalidRequestException e, HttpServletRequest request) {
    ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, INVALID_TITLE, e.getMessage(), request);
    problem.setProperty("errors", List.of(new FieldMessage(e.field(), e.getMessage())));
    return problem;
  }

  @ExceptionHandler(BudgetExceededException.class)
  ProblemDetail budgetExceeded(BudgetExceededException e, HttpServletRequest request) {
    return problem(HttpStatus.UNPROCESSABLE_CONTENT, "Budget erreicht", e.getMessage(), request);
  }

  /** Too many manual runs; {@code Retry-After} says in seconds when the next one is allowed. */
  @ExceptionHandler(RateLimitExceededException.class)
  ResponseEntity<ProblemDetail> rateLimited(
      RateLimitExceededException e, HttpServletRequest request) {
    long seconds = Math.max(1, (e.retryAfter().toMillis() + 999) / 1000);
    return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
        .header(HttpHeaders.RETRY_AFTER, Long.toString(seconds))
        .body(problem(HttpStatus.TOO_MANY_REQUESTS, "Zu viele Läufe", e.getMessage(), request));
  }

  /** Role check of a controller method ({@code @AdminOnly}); the filter chain answers the rest. */
  @ExceptionHandler(AccessDeniedException.class)
  ProblemDetail forbidden(AccessDeniedException e, HttpServletRequest request) {
    return problem(
        HttpStatus.FORBIDDEN,
        "Keine Berechtigung",
        "Die Rolle reicht für diese Anfrage nicht aus",
        request);
  }

  /** Changed concurrently between loading and saving (version check of JPA). */
  @ExceptionHandler(OptimisticLockingFailureException.class)
  ProblemDetail concurrentChange(OptimisticLockingFailureException e, HttpServletRequest request) {
    return problem(
        HttpStatus.CONFLICT,
        "Konflikt",
        "Der Datensatz wurde gleichzeitig geändert; bitte neu laden",
        request);
  }

  /** A database constraint (unique name, foreign key); the constraint itself is not shown. */
  @ExceptionHandler(DataIntegrityViolationException.class)
  ProblemDetail integrity(DataIntegrityViolationException e, HttpServletRequest request) {
    log.info(
        "Request rejected by a database constraint: {}", e.getMostSpecificCause().getMessage());
    return problem(
        HttpStatus.CONFLICT,
        "Konflikt",
        "Die Änderung verletzt eine Bedingung der Daten (z. B. ein schon vergebener Name)",
        request);
  }

  /** Unknown property in {@code sort}. */
  @ExceptionHandler(PropertyReferenceException.class)
  ProblemDetail unknownSort(PropertyReferenceException e, HttpServletRequest request) {
    ProblemDetail problem =
        problem(
            HttpStatus.BAD_REQUEST,
            INVALID_TITLE,
            "Nach \"" + e.getPropertyName() + "\" kann nicht sortiert werden",
            request);
    problem.setProperty("errors", List.of(new FieldMessage("sort", problem.getDetail())));
    return problem;
  }

  @ExceptionHandler(Exception.class)
  ProblemDetail unexpected(Exception e, HttpServletRequest request) {
    log.error("Unexpected error in a REST request", e);
    return problem(
        HttpStatus.INTERNAL_SERVER_ERROR,
        "Interner Fehler",
        "Die Anfrage ist fehlgeschlagen.",
        request);
  }

  /** Bean Validation of a request body. */
  @Override
  protected ResponseEntity<Object> handleMethodArgumentNotValid(
      MethodArgumentNotValidException e,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    List<FieldMessage> errors = new ArrayList<>();
    for (FieldError error : e.getBindingResult().getFieldErrors()) {
      errors.add(new FieldMessage(error.getField(), error.getDefaultMessage()));
    }
    e.getBindingResult()
        .getGlobalErrors()
        .forEach(error -> errors.add(new FieldMessage(null, error.getDefaultMessage())));
    return validationProblem(errors, headers, request);
  }

  /** Bean Validation of path and query parameters. */
  @Override
  protected ResponseEntity<Object> handleHandlerMethodValidationException(
      HandlerMethodValidationException e,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    List<FieldMessage> errors = new ArrayList<>();
    e.getParameterValidationResults()
        .forEach(result -> {
          String name = result.getMethodParameter().getParameterName();
          for (MessageSourceResolvable error : result.getResolvableErrors()) {
            errors.add(new FieldMessage(name, error.getDefaultMessage()));
          }
        });
    return validationProblem(errors, headers, request);
  }

  /** Unreadable JSON; the parser message is not shown, it can contain parts of the request. */
  @Override
  protected ResponseEntity<Object> handleHttpMessageNotReadable(
      HttpMessageNotReadableException e,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    ProblemDetail problem =
        ProblemDetail.forStatusAndDetail(
            HttpStatus.BAD_REQUEST, "Der Inhalt der Anfrage ist kein gültiges JSON dieser Form");
    problem.setTitle(INVALID_TITLE);
    return handleExceptionInternal(e, problem, headers, HttpStatus.BAD_REQUEST, request);
  }

  /** Adds instance and traceId to the problems of Spring MVC as well. */
  @Override
  protected ResponseEntity<Object> createResponseEntity(
      Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
    if (body instanceof ProblemDetail problem && request instanceof ServletWebRequest servlet) {
      enrich(problem, servlet.getRequest());
    }
    return super.createResponseEntity(body, headers, status, request);
  }

  private ResponseEntity<Object> validationProblem(
      List<FieldMessage> errors, HttpHeaders headers, WebRequest request) {
    ProblemDetail problem =
        ProblemDetail.forStatusAndDetail(
            HttpStatus.BAD_REQUEST, "Die Anfrage enthält ungültige Werte");
    problem.setTitle(INVALID_TITLE);
    problem.setProperty(
        "errors",
        errors.stream()
            .sorted(
                Comparator.comparing(
                    FieldMessage::field, Comparator.nullsFirst(Comparator.naturalOrder())))
            .toList());
    return handleExceptionInternal(null, problem, headers, HttpStatus.BAD_REQUEST, request);
  }

  private static ProblemDetail problem(
      HttpStatus status, String title, String detail, HttpServletRequest request) {
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
    problem.setTitle(title);
    enrich(problem, request);
    return problem;
  }

  private static void enrich(ProblemDetail problem, HttpServletRequest request) {
    if (problem.getInstance() == null && request != null) {
      problem.setInstance(java.net.URI.create(request.getRequestURI()));
    }
    String traceId = MDC.get(RequestIdFilter.MDC_KEY);
    if (traceId != null) {
      problem.setProperty("traceId", traceId);
    }
  }

  /**
   * One validation error.
   *
   * @param field request field, {@code null} for an error of the whole request
   */
  public record FieldMessage(String field, String message) {}
}
