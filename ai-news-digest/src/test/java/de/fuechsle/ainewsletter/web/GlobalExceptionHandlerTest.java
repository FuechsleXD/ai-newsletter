package de.fuechsle.ainewsletter.web;

import static org.assertj.core.api.Assertions.assertThat;

import de.fuechsle.ainewsletter.service.BudgetExceededException;
import de.fuechsle.ainewsletter.service.InvalidRequestException;
import de.fuechsle.ainewsletter.service.RateLimitExceededException;
import de.fuechsle.ainewsletter.service.InvalidRequestException;
import de.fuechsle.ainewsletter.service.RunAlreadyActiveException;
import de.fuechsle.ainewsletter.service.TopicNotFoundException;
import java.net.URI;
import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

/** Each mapping of the handler; the HTTP path is covered by the API tests. */
class GlobalExceptionHandlerTest {

  private final GlobalExceptionHandler handler = new GlobalExceptionHandler();
  private final MockHttpServletRequest request =
      new MockHttpServletRequest("GET", "/api/v1/topics/7");

  @AfterEach
  void clearMdc() {
    MDC.clear();
  }

  @Test
  void businessExceptionsBecomeProblemsWithTheirMessage() {
    ProblemDetail notFound = handler.notFound(new TopicNotFoundException(7), request);
    ProblemDetail conflict = handler.conflict(new RunAlreadyActiveException(7), request);

    assertThat(notFound.getStatus()).isEqualTo(404);
    assertThat(notFound.getDetail()).isEqualTo("Topic 7 existiert nicht");
    assertThat(notFound.getInstance()).isEqualTo(URI.create("/api/v1/topics/7"));
    assertThat(conflict.getStatus()).isEqualTo(409);
    assertThat(conflict.getTitle()).isEqualTo("Konflikt");
  }

  @Test
  void problemCarriesTheRequestIdAsTraceId() {
    MDC.put(RequestIdFilter.MDC_KEY, "abc-123");

    ProblemDetail problem = handler.notFound(new TopicNotFoundException(7), request);

    assertThat(problem.getProperties()).containsEntry("traceId", "abc-123");
  }

  @Test
  void invalidRequestIsABadRequestWithTheField() {
    ProblemDetail problem =
        handler.invalid(new InvalidRequestException("cronExpression", "Ungültig"), request);

    assertThat(problem.getStatus()).isEqualTo(400);
    assertThat(problem.getProperties())
        .containsEntry(
            "errors",
            List.of(new GlobalExceptionHandler.FieldMessage("cronExpression", "Ungültig")));
  }

  @Test
  void concurrentChangeAndConstraintViolationAreConflictsWithoutDatabaseDetails() {
    ProblemDetail locked =
        handler.concurrentChange(
            new ObjectOptimisticLockingFailureException(Object.class, 7L), request);
    ProblemDetail integrity =
        handler.integrity(
            new DataIntegrityViolationException(
                "insert", new SQLException("duplicate key value violates uq_topic_name")),
            request);

    assertThat(locked.getStatus()).isEqualTo(409);
    assertThat(integrity.getStatus()).isEqualTo(409);
    assertThat(integrity.toString()).doesNotContain("uq_topic_name");
  }

  @Test
  void budgetIsUnprocessableAndRateLimitSaysWhenToRetry() {
    ProblemDetail budget = handler.budgetExceeded(new BudgetExceededException(), request);
    ResponseEntity<ProblemDetail> limited =
        handler.rateLimited(new RateLimitExceededException(3, Duration.ofMillis(61_500)), request);

    assertThat(budget.getStatus()).isEqualTo(422);
    assertThat(limited.getStatusCode().value()).isEqualTo(429);
    assertThat(limited.getHeaders().getFirst("Retry-After")).isEqualTo("62");
    assertThat(limited.getBody().getDetail()).startsWith("Höchstens 3 Läufe pro Stunde");
  }

  @Test
  void unexpectedErrorsHideTheirDetails() {
    ProblemDetail problem =
        handler.unexpected(
            new IllegalStateException("SQL state 42P01 at table secret_stuff"), request);

    assertThat(problem.getStatus()).isEqualTo(500);
    assertThat(problem.getDetail()).isEqualTo("Die Anfrage ist fehlgeschlagen.");
    assertThat(problem.toString()).doesNotContain("secret_stuff");
  }
}
