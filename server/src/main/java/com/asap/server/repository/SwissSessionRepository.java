package com.asap.server.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.asap.server.domain.SwissSession;
import com.asap.server.global.type.ContestStatus;

public interface SwissSessionRepository extends JpaRepository<SwissSession, Long> {
  List<SwissSession> findByContestId(Long contestId);

  List<SwissSession> findByContestIdAndStatus(Long contestId, ContestStatus status);

  Optional<SwissSession> findByContestIdAndSessionNumber(Long contestId, int sessionNumber);

  Optional<SwissSession> findTopByContestIdAndSessionNumberOrderByIdDesc(Long contestId, int sessionNumber);

}