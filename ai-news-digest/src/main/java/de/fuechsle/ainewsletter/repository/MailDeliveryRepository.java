package de.fuechsle.ainewsletter.repository;

import de.fuechsle.ainewsletter.domain.MailDelivery;
import de.fuechsle.ainewsletter.domain.MailDeliveryStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MailDeliveryRepository extends JpaRepository<MailDelivery, Long> {

  Optional<MailDelivery> findByDigestRunIdAndRecipientId(Long digestRunId, Long recipientId);

  long countByDigestRunIdAndStatus(Long digestRunId, MailDeliveryStatus status);

  /** Deliveries of a run with their recipient, ordered by recipient. */
  @Query(
      "select d from MailDelivery d join fetch d.recipient r where d.digestRun.id = :runId"
          + " order by r.email")
  List<MailDelivery> findByRunWithRecipient(@Param("runId") Long runId);
}
