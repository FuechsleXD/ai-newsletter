package de.fuechsle.ainewsletter.repository;

import de.fuechsle.ainewsletter.domain.AiModel;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AiModelRepository extends JpaRepository<AiModel, Long> {

  /** Model with its provider in one query. */
  @Query("select m from AiModel m join fetch m.provider where m.id = :id")
  Optional<AiModel> findWithProvider(@Param("id") Long id);

  boolean existsByProviderIdAndModelName(Long providerId, String modelName);

  /** Models with their provider; each filter applies only if it is not {@code null}. */
  @EntityGraph(attributePaths = "provider")
  @Query(
      """
      select m from AiModel m
      where (:providerId is null or m.provider.id = :providerId)
        and (:webSearch is null or m.supportsWebSearch = :webSearch)
        and (:structuredOutput is null or m.supportsStructuredOutput = :structuredOutput)
      """)
  Page<AiModel> findFiltered(
      @Param("providerId") Long providerId,
      @Param("webSearch") Boolean webSearch,
      @Param("structuredOutput") Boolean structuredOutput,
      Pageable pageable);
}
