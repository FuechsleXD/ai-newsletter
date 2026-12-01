package de.fuechsle.ainewsletter.web.recipient;

import de.fuechsle.ainewsletter.domain.Recipient;
import de.fuechsle.ainewsletter.security.AdminOnly;
import de.fuechsle.ainewsletter.security.ViewerOrAdmin;
import de.fuechsle.ainewsletter.service.RecipientService;
import de.fuechsle.ainewsletter.web.ApiVersions;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.Instant;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PagedModel;
import org.springframework.data.web.SortDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Mail recipients (docs/05-api.md); addresses are stored in lower case. */
@RestController
@ViewerOrAdmin
@RequestMapping(ApiVersions.BASE + "/recipients")
public class RecipientController {

  private final RecipientService recipients;

  public RecipientController(RecipientService recipients) {
    this.recipients = recipients;
  }

  @GetMapping
  public PagedModel<RecipientResponse> list(
      @ParameterObject @SortDefault(sort = "email", direction = Sort.Direction.ASC)
          Pageable pageable) {
    return new PagedModel<>(recipients.list(pageable).map(RecipientResponse::from));
  }

  @GetMapping("/{id}")
  public RecipientResponse get(@PathVariable long id) {
    return RecipientResponse.from(recipients.get(id));
  }

  @AdminOnly
  @PostMapping
  public ResponseEntity<RecipientResponse> create(@Valid @RequestBody RecipientRequest request) {
    Recipient recipient = recipients.create(request.email(), request.displayName());
    return ResponseEntity.created(URI.create(ApiVersions.BASE + "/recipients/" + recipient.getId()))
        .body(RecipientResponse.from(recipient));
  }

  @AdminOnly
  @PutMapping("/{id}")
  public RecipientResponse update(
      @PathVariable long id, @Valid @RequestBody RecipientRequest request) {
    return RecipientResponse.from(
        recipients.update(
            id,
            ApiVersions.required(request.version()),
            request.email(),
            request.displayName(),
            !Boolean.FALSE.equals(request.active())));
  }

  @AdminOnly
  @PostMapping("/{id}/deactivate")
  public RecipientResponse deactivate(@PathVariable long id) {
    return RecipientResponse.from(recipients.deactivate(id));
  }

  /**
   * @param active only when changing; {@code null} means active
   * @param version version of the loaded recipient; required when changing
   */
  public record RecipientRequest(
      @NotBlank @Email @Size(max = 320) String email,
      @Size(max = 200) String displayName,
      Boolean active,
      Long version) {}

  public record RecipientResponse(
      long id,
      String email,
      String displayName,
      boolean active,
      long version,
      Instant createdAt,
      Instant updatedAt) {

    static RecipientResponse from(Recipient recipient) {
      return new RecipientResponse(
          recipient.getId(),
          recipient.getEmail(),
          recipient.getDisplayName(),
          recipient.isActive(),
          recipient.getVersion(),
          recipient.getCreatedAt(),
          recipient.getUpdatedAt());
    }
  }
}
