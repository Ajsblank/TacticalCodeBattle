package com.asap.server.repository;

import java.util.List;
import java.time.LocalDateTime;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.asap.server.domain.CodeBattleSubmission;
import com.asap.server.global.type.Language;

@Repository
public interface CodeBattleSubmissionRepository extends JpaRepository<CodeBattleSubmission, Long> {
    interface SubmissionSummary {
        Long getSubmissionId();
        Language getLanguage();
        LocalDateTime getSubmittedAt();
    }

    @Query("""
            select s.id as submissionId, s.language as language, s.createdAt as submittedAt
            from CodeBattleSubmission s
            where s.contest.id = :contestId and s.user.id = :userId
            order by s.createdAt desc, s.id desc
            """)
    List<SubmissionSummary> findSummaries(@Param("contestId") Long contestId, @Param("userId") Long userId);

    List<CodeBattleSubmission> findByContestIdAndUserId(Long contestId, Long userId);

    List<CodeBattleSubmission> findByContest_Id(Long contestId);

    java.util.Optional<CodeBattleSubmission> findByIdAndContest_Id(Long submissionId, Long contestId);

}