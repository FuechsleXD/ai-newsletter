package de.fuechsle.ainewsletter.service;

import de.fuechsle.ainewsletter.domain.AiProvider;
import de.fuechsle.ainewsletter.repository.AiProviderRepository;
import de.fuechsle.ainewsletter.secret.SecretNotFoundException;
import de.fuechsle.ainewsletter.secret.SecretProvider;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * AI providers. Only the name of the secret is stored; the API exposes whether the secret exists,
 * never its value (docs/06-security.md). New providers need code ({@code NewsProvider}), so they
 * are not created over the API.
 */
@Service
public class ProviderService {

  static final String KIND = "Anbieter";

  private final AiProviderRepository providers;
  private final SecretProvider secrets;
  private final TopicService topics;

  public ProviderService(
      AiProviderRepository providers, SecretProvider secrets, TopicService topics) {
    this.providers = providers;
    this.secrets = secrets;
    this.topics = topics;
  }

  @Transactional(readOnly = true)
  public Page<AiProvider> list(Pageable pageable) {
    return providers.findAll(pageable);
  }

  @Transactional(readOnly = true)
  public AiProvider get(long id) {
    return providers.findById(id).orElseThrow(() -> new ResourceNotFoundException(KIND, id));
  }

  /**
   * Changes the provider. Switching it off is rejected while an active topic depends on its models.
   *
   * @param maxConcurrentCalls {@code null} uses the default ({@code newsdigest.ai})
   */
  @Transactional
  public AiProvider update(
      long id,
      long version,
      String displayName,
      String secretName,
      Integer maxConcurrentCalls,
      boolean active) {
    AiProvider provider = get(id);
    VersionConflictException.check(KIND, id, version, provider.getVersion());
    if (!active) {
      topics.ensureActiveTopicsKeepRunning(
          KIND + " \"" + provider.getDisplayName() + "\"",
          model -> model.getProvider().getId().equals(id),
          model -> model.getProvider().getId().equals(id));
    }
    provider.setDisplayName(displayName);
    provider.setSecretName(secretName);
    provider.setMaxConcurrentCalls(maxConcurrentCalls);
    provider.setActive(active);
    return provider;
  }

  /** Whether the secret of the provider exists and is not empty; the value is not kept. */
  public boolean secretPresent(AiProvider provider) {
    try {
      secrets.getSecret(provider.getSecretName());
      return true;
    } catch (SecretNotFoundException e) {
      return false;
    }
  }
}
