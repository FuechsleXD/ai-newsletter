package de.fuechsle.ainewsletter.web.provider;

import de.fuechsle.ainewsletter.domain.AiProvider;
import de.fuechsle.ainewsletter.security.AdminOnly;
import de.fuechsle.ainewsletter.security.ViewerOrAdmin;
import de.fuechsle.ainewsletter.service.ProviderService;
import de.fuechsle.ainewsletter.web.ApiVersions;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PagedModel;
import org.springframework.data.web.SortDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * AI providers (docs/05-api.md). The response names the secret and whether it exists, never its
 * value (golden rule 4). Providers are not created over the API, each needs its own code.
 */
@RestController
@ViewerOrAdmin
@RequestMapping(ApiVersions.BASE + "/providers")
public class ProviderController {

  private final ProviderService providers;

  public ProviderController(ProviderService providers) {
    this.providers = providers;
  }

  @GetMapping
  public PagedModel<ProviderResponse> list(
      @ParameterObject @SortDefault(sort = "code", direction = Sort.Direction.ASC)
          Pageable pageable) {
    return new PagedModel<>(providers.list(pageable).map(this::response));
  }

  @GetMapping("/{id}")
  public ProviderResponse get(@PathVariable long id) {
    return response(providers.get(id));
  }

  @AdminOnly
  @PutMapping("/{id}")
  public ProviderResponse update(
      @PathVariable long id, @Valid @RequestBody ProviderRequest request) {
    return response(
        providers.update(
            id,
            ApiVersions.required(request.version()),
            request.displayName(),
            request.secretName(),
            request.maxConcurrentCalls(),
            request.active()));
  }

  private ProviderResponse response(AiProvider provider) {
    return new ProviderResponse(
        provider.getId(),
        provider.getCode(),
        provider.getDisplayName(),
        provider.getSecretName(),
        providers.secretPresent(provider),
        provider.getMaxConcurrentCalls(),
        provider.isActive(),
        provider.getVersion(),
        provider.getCreatedAt(),
        provider.getUpdatedAt());
  }

  /**
   * @param secretName name in AWS Secrets Manager (locally an environment variable), e.g. {@code
   *     newsdigest/prod/ai/anthropic}; never the key itself
   * @param maxConcurrentCalls {@code null} uses the default
   */
  public record ProviderRequest(
      @NotBlank @Size(max = 100) String displayName,
      @NotBlank @Size(max = 255) @Pattern(regexp = "[A-Za-z0-9/_+=.@-]+") String secretName,
      @Positive Integer maxConcurrentCalls,
      @NotNull Boolean active,
      Long version) {}

  /**
   * @param secretPresent whether the secret exists and is not empty
   */
  public record ProviderResponse(
      long id,
      String code,
      String displayName,
      String secretName,
      boolean secretPresent,
      Integer maxConcurrentCalls,
      boolean active,
      long version,
      Instant createdAt,
      Instant updatedAt) {}
}
