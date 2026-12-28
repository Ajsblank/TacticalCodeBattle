package com.asap.server.repository;

import com.asap.server.domain.FullLeagueMatch;
import com.asap.server.global.type.QueueStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;

public interface FullLeagueMatchRepository extends JpaRepository<FullLeagueMatch, Long> {
    List<FullLeagueMatch> findAllByContestId(Long contestId);

    default List<FullLeagueMatch> findAllByContestIdAndStatusIn(Long contestId, Collection<QueueStatus> status) {
        return null;
    }

    boolean existsByContestIdAndStatusIn(Long contestId, Collection<QueueStatus> status);
    @Modifying
    @Query("""
                UPDATE FullLeagueMatch m
                SET m.status = :newStatus
                WHERE m.contest.id = :contestId
                  AND m.status = :oldStatus
            """)
    int updateStatusByContestIdAndStatus(
            Long contestId,
            QueueStatus oldStatus,
            QueueStatus newStatus
    );
}
