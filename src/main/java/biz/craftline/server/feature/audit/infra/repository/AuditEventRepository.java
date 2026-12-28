package biz.craftline.server.feature.audit.infra.repository;

import biz.craftline.server.feature.audit.infra.entity.AuditEventEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface AuditEventRepository extends JpaRepository<AuditEventEntity, Long> {

    List<AuditEventEntity> findAllByOrderByOccurredAtDescIdDesc(Pageable pageable);

    List<AuditEventEntity> findByBusinessIdInOrderByOccurredAtDescIdDesc(List<Long> businessIds, Pageable pageable);

    List<AuditEventEntity> findByActorUserIdOrderByOccurredAtDescIdDesc(Long actorUserId, Pageable pageable);

    @Query("""
            SELECT e FROM AuditEventEntity e
            WHERE e.businessId IN :businessIds
               OR e.actorUserId IN :actorUserIds
            ORDER BY e.occurredAt DESC, e.id DESC
            """)
    List<AuditEventEntity> findVisibleForBusinesses(
            @Param("businessIds") Collection<Long> businessIds,
            @Param("actorUserIds") Collection<Long> actorUserIds,
            Pageable pageable);

    @Query("""
            SELECT e FROM AuditEventEntity e
            WHERE e.occurredAt >= :start AND e.occurredAt < :end
            ORDER BY e.occurredAt DESC, e.id DESC
            """)
    List<AuditEventEntity> findAllBetween(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end,
                                          Pageable pageable);

    @Query("""
            SELECT e FROM AuditEventEntity e
            WHERE e.actorUserId = :actorUserId AND e.occurredAt >= :start AND e.occurredAt < :end
            ORDER BY e.occurredAt DESC, e.id DESC
            """)
    List<AuditEventEntity> findByActorBetween(@Param("actorUserId") Long actorUserId,
                                              @Param("start") LocalDateTime start, @Param("end") LocalDateTime end,
                                              Pageable pageable);

    @Query("""
            SELECT e FROM AuditEventEntity e
            WHERE (e.businessId IN :businessIds OR e.actorUserId IN :actorUserIds)
              AND e.occurredAt >= :start AND e.occurredAt < :end
            ORDER BY e.occurredAt DESC, e.id DESC
            """)
    List<AuditEventEntity> findVisibleForBusinessesBetween(
            @Param("businessIds") Collection<Long> businessIds,
            @Param("actorUserIds") Collection<Long> actorUserIds,
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end,
            Pageable pageable);
}
