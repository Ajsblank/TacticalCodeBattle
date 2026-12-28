package com.asap.server.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import com.asap.server.domain.CodeMatch;
import com.asap.server.global.type.QueueStatus;

@Repository
public interface ContestMatchRepository extends JpaRepository<CodeMatch, Long> {
    interface SubmissionMatch {
        Long getSubmissionId();

        Long getMatchId();

        Long getAiId();

        Long getWinnerId();

        QueueStatus getMatchStatus();

        String getLog();
    }

    @Modifying
    @Query("update CodeMatch m set m.status = :queued where m.id = :matchId and m.status = :pending")
    int updatePendingStatus(@Param("matchId") Long matchId, @Param("pending") QueueStatus pending,
                            @Param("queued") QueueStatus queued);

    @Modifying
    @Query("update CodeMatch m set m.status = :queued where m.id in :matchIds and m.status = :pending")
    int updatePendingStatus(@Param("matchIds") List<Long> matchIds, @Param("pending") QueueStatus pending,
                            @Param("queued") QueueStatus queued);


    @Query("""
            select m.user1Submission.id as submissionId, m.id as matchId, m.aiOrder as aiId,
                   winner.id as winnerId, m.status as matchStatus, m.log as log
            from CodeMatch m left join m.winner winner
            where m.user1Submission.id in :submissionIds and m.contest.id = :contestId
              and m.user1.id = :userId and m.user2.id = :aiUserId
            order by m.aiOrder, m.id
            """)
    List<SubmissionMatch> findAiMatchesForSubmissions(@Param("submissionIds") List<Long> submissionIds,
                                                      @Param("contestId") Long contestId, @Param("userId") Long userId, @Param("aiUserId") Long aiUserId);

    List<CodeMatch> findByContestId(Long contestId);

    List<CodeMatch> findByUser1_IdAndContest_Id(Long user1Id, Long contestId);

    long countByContestId(Long contestId);

    long countByContestIdAndLogIsNotNull(Long contestId);
}