package com.asap.server.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.asap.server.domain.CodeBattleMatch;

@Repository
public interface CodeBattleMatchRepository extends JpaRepository<CodeBattleMatch, Long> {

        List<CodeBattleMatch> findByContestId(Long contestId);

        List<CodeBattleMatch> findByUser1_IdAndContest_Id(Long user1Id, Long contestId);

        long countByContestId(Long contestId);
        
        long countByContestIdAndLogIsNotNull(Long contestId);

        Optional<CodeBattleMatch> findByUser1Submission_IdAndAiOrder(Long submission1Id, Long aiOrder);

}