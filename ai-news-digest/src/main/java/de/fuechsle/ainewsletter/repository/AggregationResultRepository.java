package de.fuechsle.ainewsletter.repository;

import de.fuechsle.ainewsletter.domain.AggregationResult;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Usage and cost of the aggregator call, keyed by the run ID. */
public interface AggregationResultRepository extends JpaRepository<AggregationResult, Long> {

  /** Aggregation of a run with its model. */
  @Query("select a from AggregationResult a join fetch a.model where a.digestRun.id = :runId")
  Optional<AggregationResult> findByRunWithModel(@Param("runId") Long runId);
}
