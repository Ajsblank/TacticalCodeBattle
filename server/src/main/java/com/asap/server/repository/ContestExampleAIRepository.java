package com.asap.server.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.asap.server.domain.ContestExampleAi;

@Repository
public interface ContestExampleAIRepository extends JpaRepository<ContestExampleAi, Long> {
    List<ContestExampleAi> findByContestIdOrderByExampleOrderAsc(Long contestId);

    List<ContestExampleAi> findByContestId(Long contestId);

    void deleteByContestId(Long contestId);
}