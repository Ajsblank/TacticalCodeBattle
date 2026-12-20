package com.asap.server.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.asap.server.domain.CodeBattleMatch;

@Repository
public interface CodeBattleMatchRepository extends JpaRepository<CodeBattleMatch, Long> {

        List<CodeBattleMatch> findByContestId(Long contestId);

        List<CodeBattleMatch> findByUser1_IdAndContest_Id(Long user1Id, Long contestId);

        long countByContestId(Long contestId);
        
        long countByContestIdAndLogIsNotNull(Long contestId);
}