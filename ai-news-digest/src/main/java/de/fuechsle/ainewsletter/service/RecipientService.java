package de.fuechsle.ainewsletter.service;

import de.fuechsle.ainewsletter.domain.Recipient;
import de.fuechsle.ainewsletter.repository.RecipientRepository;
import java.util.Locale;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Mail recipients. Addresses are stored in lower case and are unique. A recipient can always be
 * switched off (e.g. after a bounce, docs/betrieb/alarme.md), even if a topic is left without one;
 * the topic then sends no mail until it gets a recipient again.
 */
@Service
public class RecipientService {

  static final String KIND = "Empfänger";

  private final RecipientRepository recipients;

  public RecipientService(RecipientRepository recipients) {
    this.recipients = recipients;
  }

  @Transactional(readOnly = true)
  public Page<Recipient> list(Pageable pageable) {
    return recipients.findAll(pageable);
  }

  @Transactional(readOnly = true)
  public Recipient get(long id) {
    return recipients.findById(id).orElseThrow(() -> new ResourceNotFoundException(KIND, id));
  }

  @Transactional
  public Recipient create(String email, String displayName) {
    if (recipients.existsByEmail(normalize(email))) {
      throw addressTaken();
    }
    Recipient recipient = new Recipient(email);
    recipient.setDisplayName(displayName);
    return recipients.save(recipient);
  }

  @Transactional
  public Recipient update(long id, long version, String email, String displayName, boolean active) {
    Recipient recipient = get(id);
    VersionConflictException.check(KIND, id, version, recipient.getVersion());
    if (recipients.existsByEmailAndIdNot(normalize(email), id)) {
      throw addressTaken();
    }
    recipient.setEmail(email);
    recipient.setDisplayName(displayName);
    recipient.setActive(active);
    return recipient;
  }

  @Transactional
  public Recipient deactivate(long id) {
    Recipient recipient = get(id);
    recipient.setActive(false);
    return recipient;
  }

  private static String normalize(String email) {
    return email.trim().toLowerCase(Locale.ROOT);
  }

  // The address is not repeated: it is personal data and must not end up in logs (golden rule 9)
  private static ResourceConflictException addressTaken() {
    return new ResourceConflictException("Diese Adresse ist schon eingetragen");
  }
}
