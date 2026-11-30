package de.fuechsle.ainewsletter.repository;

import de.fuechsle.ainewsletter.domain.ProviderResult;
import de.fuechsle.ainewsletter.domain.ProviderResultStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProviderResultRepository extends JpaRepository<ProviderResult, Long> {

  Optional<ProviderResult> findByDigestRunIdAndModelId(Long digestRunId, Long modelId);

  boolean existsByDigestRunIdAndStatus(Long digestRunId, ProviderResultStatus status);

  /** Results of a run with their model, in the order of the models. */
  @Query(
      "select p from ProviderResult p join fetch p.model m join fetch m.provider"
          + " where p.digestRun.id = :runId order by m.displayName, p.id")
  List<ProviderResult> findByRunWithModel(@Param("runId") Long runId);
}
