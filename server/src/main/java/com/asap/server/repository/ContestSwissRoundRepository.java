package com.asap.server.repository;

import java.util.List;

import com.asap.server.global.type.ContestStatus;
import com.asap.server.global.type.QueueStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import com.asap.server.domain.ContestSwissRound;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ContestSwissRoundRepository extends JpaRepository<ContestSwissRound, Long> {
    List<ContestSwissRound> findBySessionId(Long sessionId);

    List<ContestSwissRound> findBySessionIdOrderByRoundNumber(Long sessionId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update ContestSwissRound r
               set r.queueStatus = :queueStatus
             where r.id = :roundId
            """)
    int updateQueueStatus(@Param("roundId") Long roundId,
                          @Param("queueStatus") QueueStatus queueStatus);

}