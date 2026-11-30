package de.fuechsle.ainewsletter.render;

import de.fuechsle.ainewsletter.domain.DigestRun;
import de.fuechsle.ainewsletter.repository.DigestRunRepository;
import de.fuechsle.ainewsletter.service.DocumentNotAvailableException;
import de.fuechsle.ainewsletter.service.RunNotFoundException;
import de.fuechsle.ainewsletter.storage.DigestStorage;
import org.springframework.stereotype.Service;

/**
 * PDF and mail of a finished run for the API ({@code /runs/{id}/pdf}, {@code
 * /runs/{id}/mail-preview}). The PDF comes from the storage (locally or S3) through the app, so no
 * storage URL reaches the client; the mail is rendered again from the stored aggregate, exactly as
 * it was sent.
 */
@Service
public class RunDocumentService {

  private final DigestRunRepository runs;
  private final DigestStorage storage;
  private final RenderDigestService renderService;
  private final DigestRenderer renderer;

  public RunDocumentService(
      DigestRunRepository runs,
      DigestStorage storage,
      RenderDigestService renderService,
      DigestRenderer renderer) {
    this.runs = runs;
    this.storage = storage;
    this.renderService = renderService;
    this.renderer = renderer;
  }

  public byte[] pdf(long runId) {
    String key = run(runId).getPdfS3Key();
    if (key == null) {
      throw new DocumentNotAvailableException(runId, "kein PDF");
    }
    return storage.load(key);
  }

  /** The HTML part of the mail of the run. */
  public String mailHtml(long runId) {
    if (run(runId).getAggregateJson() == null) {
      throw new DocumentNotAvailableException(runId, "keinen Digest");
    }
    return renderer.mailHtml(renderService.view(runId));
  }

  private DigestRun run(long runId) {
    return runs.findById(runId).orElseThrow(() -> new RunNotFoundException(runId));
  }
}
