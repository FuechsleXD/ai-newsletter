package de.fuechsle.ainewsletter.web.topic;

import de.fuechsle.ainewsletter.domain.Topic;
import de.fuechsle.ainewsletter.security.AdminOnly;
import de.fuechsle.ainewsletter.security.ViewerOrAdmin;
import de.fuechsle.ainewsletter.service.TopicService;
import de.fuechsle.ainewsletter.web.ApiVersions;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.util.List;
import java.util.Set;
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

/** Topics with their research models and recipients (docs/05-api.md). */
@RestController
@ViewerOrAdmin
@RequestMapping(ApiVersions.BASE + "/topics")
public class TopicController {

  private final TopicService topics;

  public TopicController(TopicService topics) {
    this.topics = topics;
  }

  @GetMapping
  public PagedModel<TopicResponse> list(
      @ParameterObject @SortDefault(sort = "name", direction = Sort.Direction.ASC)
          Pageable pageable) {
    return new PagedModel<>(topics.list(pageable).map(TopicResponse::from));
  }

  @GetMapping("/{id}")
  public TopicResponse get(@PathVariable long id) {
    return TopicResponse.from(topics.get(id));
  }

  @AdminOnly
  @PostMapping
  public ResponseEntity<TopicResponse> create(@Valid @RequestBody TopicRequest request) {
    Topic topic = topics.create(request.values());
    return ResponseEntity.created(URI.create(ApiVersions.BASE + "/topics/" + topic.getId()))
        .body(TopicResponse.from(topic));
  }

  @AdminOnly
  @PutMapping("/{id}")
  public TopicResponse update(@PathVariable long id, @Valid @RequestBody TopicRequest request) {
    return TopicResponse.from(
        topics.update(id, ApiVersions.required(request.version()), request.values()));
  }

  @AdminOnly
  @PostMapping("/{id}/deactivate")
  public TopicResponse deactivate(@PathVariable long id) {
    return TopicResponse.from(topics.deactivate(id));
  }

  @GetMapping("/{id}/models")
  public ModelIds models(@PathVariable long id) {
    return new ModelIds(topics.modelIds(id));
  }

  /** Replaces the research models of the topic. */
  @AdminOnly
  @PutMapping("/{id}/models")
  public ModelIds setModels(@PathVariable long id, @Valid @RequestBody ModelIdsRequest request) {
    return new ModelIds(topics.setModels(id, request.modelIds()));
  }

  @GetMapping("/{id}/recipients")
  public RecipientIds recipients(@PathVariable long id) {
    return new RecipientIds(topics.recipientIds(id));
  }

  /** Replaces the recipients of the topic. */
  @AdminOnly
  @PutMapping("/{id}/recipients")
  public RecipientIds setRecipients(
      @PathVariable long id, @Valid @RequestBody RecipientIdsRequest request) {
    return new RecipientIds(topics.setRecipients(id, request.recipientIds()));
  }

  public record ModelIdsRequest(@NotNull Set<@NotNull Long> modelIds) {}

  public record ModelIds(List<Long> modelIds) {}

  public record RecipientIdsRequest(@NotNull Set<@NotNull Long> recipientIds) {}

  public record RecipientIds(List<Long> recipientIds) {}
}
