package com.asap.server.repository;

import java.util.List;

import com.asap.server.global.type.QueueStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.asap.server.domain.SwissMatch;

public interface SwissMatchRepository extends JpaRepository<SwissMatch, Long> {
    List<SwissMatch> findByRoundId(Long roundId);

    List<SwissMatch> findByRound_Session_Id(Long sessionId);

    @Query("SELECT m FROM SwissMatch m " +
            "LEFT JOIN FETCH m.user1 " +
            "LEFT JOIN FETCH m.user2 " +
            "LEFT JOIN FETCH m.winner " +
            "LEFT JOIN FETCH m.round r " +
            "LEFT JOIN FETCH r.session s " +
            "LEFT JOIN FETCH s.contest " +
            "WHERE m.id IN :ids")
    List<SwissMatch> findAllByIdWithFetch(@Param("ids") List<Long> ids);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            
            UPDATE SwissMatch m
                 SET m.status = :queueStatus
               WHERE m.round.id = :roundId
                 AND m.status = :oldStatus
            """)
    int updateQueueStatus(
            @Param("roundId") Long roundId,
            @Param("oldStatus") QueueStatus oldStatus,
            @Param("queueStatus") QueueStatus queueStatus
    );
    boolean existsByRoundIdAndStatusIn(Long roundId, List<QueueStatus> statuses);
}
