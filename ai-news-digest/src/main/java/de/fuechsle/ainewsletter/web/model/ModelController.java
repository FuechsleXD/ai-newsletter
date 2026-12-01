package de.fuechsle.ainewsletter.web.model;

import de.fuechsle.ainewsletter.domain.AiModel;
import de.fuechsle.ainewsletter.security.AdminOnly;
import de.fuechsle.ainewsletter.security.ViewerOrAdmin;
import de.fuechsle.ainewsletter.service.ModelService;
import de.fuechsle.ainewsletter.web.ApiVersions;
import jakarta.validation.Valid;
import java.net.URI;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** AI models with capabilities and prices (docs/05-api.md). */
@RestController
@ViewerOrAdmin
@RequestMapping(ApiVersions.BASE + "/models")
public class ModelController {

  private final ModelService models;

  public ModelController(ModelService models) {
    this.models = models;
  }

  /** Models; each filter applies only if it is set. */
  @GetMapping
  public PagedModel<ModelResponse> list(
      @RequestParam(required = false) Long providerId,
      @RequestParam(required = false) Boolean webSearch,
      @RequestParam(required = false) Boolean structuredOutput,
      @ParameterObject @SortDefault(sort = "displayName", direction = Sort.Direction.ASC)
          Pageable pageable) {
    return new PagedModel<>(
        models.list(providerId, webSearch, structuredOutput, pageable).map(ModelResponse::from));
  }

  @GetMapping("/{id}")
  public ModelResponse get(@PathVariable long id) {
    return ModelResponse.from(models.get(id));
  }

  @AdminOnly
  @PostMapping
  public ResponseEntity<ModelResponse> create(@Valid @RequestBody ModelRequest request) {
    AiModel model = models.create(request.values());
    return ResponseEntity.created(URI.create(ApiVersions.BASE + "/models/" + model.getId()))
        .body(ModelResponse.from(model));
  }

  @AdminOnly
  @PutMapping("/{id}")
  public ModelResponse update(@PathVariable long id, @Valid @RequestBody ModelRequest request) {
    return ModelResponse.from(
        models.update(id, ApiVersions.required(request.version()), request.values()));
  }

  @AdminOnly
  @PostMapping("/{id}/deactivate")
  public ModelResponse deactivate(@PathVariable long id) {
    return ModelResponse.from(models.deactivate(id));
  }
}
