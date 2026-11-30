package de.fuechsle.ainewsletter.web.run;

import de.fuechsle.ainewsletter.domain.DigestRun;
import de.fuechsle.ainewsletter.domain.RunStatus;
import java.time.Instant;
import java.time.LocalDate;

/**
 * A run in the list.
 *
 * @param pdfAvailable whether {@code /runs/{id}/pdf} has a PDF
 */
public record RunResponse(
    long id,
    long topicId,
    String topicName,
    RunStatus status,
    LocalDate periodFrom,
    LocalDate periodTo,
    Instant startedAt,
    Instant finishedAt,
    String promptVersion,
    String errorMessage,
    boolean pdfAvailable) {

  static RunResponse from(DigestRun run) {
    return new RunResponse(
        run.getId(),
        run.getTopic().getId(),
        run.getTopic().getName(),
        run.getStatus(),
        run.getPeriodFrom(),
        run.getPeriodTo(),
        run.getStartedAt(),
        run.getFinishedAt(),
        run.getPromptVersion(),
        run.getErrorMessage(),
        run.getPdfS3Key() != null);
  }
}
